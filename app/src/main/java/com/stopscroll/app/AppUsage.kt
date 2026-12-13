package com.stopscroll.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

data class AppUsage(val pkg: String, val label: String, val millis: Long, val icon: ImageBitmap?)

data class UsageSnapshot(
    val top: List<AppUsage>,
    val totalMillis: Long,
    val perPackage: Map<String, Long>,
    val unlocks: Int = 0
)

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    val m = s / 60
    return when {
        s < 60 -> "$s s"
        m < 60 -> "$m min"
        else -> "${m / 60} h %02d".format(m % 60)
    }
}

object AppUsageProvider {

    private val iconCache = ConcurrentHashMap<String, ImageBitmap>()
    private val labelCache = ConcurrentHashMap<String, String>()

    private class Scan(val totals: Map<String, Long>, val foreground: String?, val events: Int, val unlocks: Int)

    fun startOfDay(): Long {
        val c = Calendar.getInstance()
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    /**
     * Parcourt les événements d'usage et calcule le temps passé au premier plan par app,
     * y compris la session en cours (c'est ce qui rend l'affichage « en direct »).
     */
    private fun scan(ctx: Context, from: Long, to: Long): Scan {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(from, to)
        val e = UsageEvents.Event()
        val totals = HashMap<String, Long>()
        var cur: String? = null
        var curStart = 0L
        var count = 0
        var unlocks = 0

        fun close(at: Long) {
            val c = cur
            if (c != null) {
                totals[c] = (totals[c] ?: 0L) + (at - curStart).coerceAtLeast(0L)
            }
            cur = null
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            count++
            val pkg = e.packageName ?: continue
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (cur != pkg) {
                        close(e.timeStamp)
                        cur = pkg
                        curStart = e.timeStamp
                    }
                }
                UsageEvents.Event.ACTIVITY_PAUSED -> {
                    if (cur == pkg) close(e.timeStamp)
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> close(e.timeStamp)
                UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
            }
        }

        val fg = cur
        if (fg != null) {
            totals[fg] = (totals[fg] ?: 0L) + (to - curStart).coerceAtLeast(0L)
        }
        return Scan(totals, fg, count, unlocks)
    }

    /**
     * Temps passé par application un jour donné (apps lançables uniquement, sans StopScroll ni l'écran
     * d'accueil). Le temps écran éteint n'est pas compté : SCREEN_NON_INTERACTIVE ferme la session.
     */
    fun perAppFor(ctx: Context, date: java.time.LocalDate): Map<String, Long> {
        val zone = java.time.ZoneId.systemDefault()
        val from = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = minOf(end, System.currentTimeMillis())
        if (to <= from) return emptyMap()
        val per = scan(ctx, from, to).totals
        val pm = ctx.packageManager
        val launcher = homePackage(ctx)
        return per.filter {
            it.value >= 1000 &&
                it.key != ctx.packageName &&
                it.key != launcher &&
                pm.getLaunchIntentForPackage(it.key) != null
        }
    }

    /** Temps d'écran total d'un jour donné (mêmes filtres que l'affichage « en direct »). */
    fun totalFor(ctx: Context, date: java.time.LocalDate): Long = perAppFor(ctx, date).values.sum()

    /** Toutes les apps lançables installées (pour choisir quoi bloquer). */
    fun installedApps(ctx: Context): List<AppUsage> {
        val pm = ctx.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcher = homePackage(ctx)
        return pm.queryIntentActivities(i, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != launcher && !BlockCatalog.isProtected(it, ctx) }
            .map { AppUsage(it, labelOf(ctx, it), 0L, iconOf(ctx, it)) }
            .sortedBy { it.label.lowercase() }
    }

    /** App actuellement au premier plan (null si écran éteint ou inconnu). */
    fun currentForeground(ctx: Context): String? {
        val now = System.currentTimeMillis()
        val recent = scan(ctx, now - 15 * 60_000L, now)
        if (recent.events > 0) return recent.foreground
        return scan(ctx, startOfDay(), now).foreground
    }

    /** Top des apps les plus utilisées aujourd'hui. */
    fun snapshot(ctx: Context, topN: Int = 5): UsageSnapshot {
        val now = System.currentTimeMillis()
        val sc = scan(ctx, startOfDay(), now)
        val per = sc.totals
        val pm = ctx.packageManager
        val launcher = homePackage(ctx)

        val entries = per.entries
            .filter {
                it.value >= 1000 &&
                    it.key != ctx.packageName &&
                    it.key != launcher &&
                    pm.getLaunchIntentForPackage(it.key) != null
            }
            .sortedByDescending { it.value }

        val top = entries.take(topN).map {
            AppUsage(it.key, labelOf(ctx, it.key), it.value, iconOf(ctx, it.key))
        }
        return UsageSnapshot(top, entries.sumOf { it.value }, per, sc.unlocks)
    }

    fun homePackage(ctx: Context): String? {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return ctx.packageManager
            .resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }

    fun labelOf(ctx: Context, pkg: String): String =
        labelCache.getOrPut(pkg) {
            try {
                val pm = ctx.packageManager
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) {
                pkg
            }
        }

    fun iconOf(ctx: Context, pkg: String): ImageBitmap? {
        iconCache[pkg]?.let { return it }
        return try {
            val bmp = ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap()
            iconCache[pkg] = bmp
            bmp
        } catch (e: Exception) {
            null
        }
    }
}
