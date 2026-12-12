package com.stopscroll.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalTime
import java.util.Calendar
import kotlin.math.roundToInt

data class ScreenReport(
    val avgMs: Long,            // moyenne par jour sur 7 jours
    val prevAvgMs: Long?,       // moyenne des 7 jours d'avant (null = pas assez de données)
    val changePct: Int?,        // variation vs semaine dernière (négatif = mieux)
    val baselineMs: Long,       // moyenne de départ (0 = pas encore connue)
    val sincePct: Int?,         // variation depuis le début
    val daysCounted: Int,
    val todayMs: Long,
    val yesterdayMs: Long?,     // temps d'écran d'hier (null = inconnu)
    val streak: Int,            // jours d'affilée sous l'objectif
    val goalMin: Int
)

/** Historique du temps d'écran jour par jour, conservé par l'app. */
object ScreenHistory {

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_history", Context.MODE_PRIVATE)
    private fun key(d: LocalDate) = "ms_$d"

    private fun value(ctx: Context, d: LocalDate): Long? {
        val v = p(ctx).getLong(key(d), -1L)
        return if (v > 0) v else null
    }

    /** Récupère les jours passés (au 1er lancement) et met à jour aujourd'hui. */
    fun refresh(ctx: Context) {
        if (!UsageStatsHelper.hasPermission(ctx)) return
        val prefs = p(ctx)
        val today = LocalDate.now()
        val ed = prefs.edit()
        for (i in 13 downTo 1) {
            val d = today.minusDays(i.toLong())
            if (!prefs.contains(key(d))) {
                val ms = AppUsageProvider.totalFor(ctx, d)
                ed.putLong(key(d), if (ms > 0) ms else -1L)
            }
        }
        val t = AppUsageProvider.totalFor(ctx, today)
        if (t > 0) ed.putLong(key(today), t)
        ed.apply()
    }

    private fun streak(ctx: Context, goalMs: Long): Int {
        var n = 0
        var d = LocalDate.now().minusDays(1)
        while (n < 60) {
            val v = value(ctx, d) ?: break
            if (v > goalMs) break
            n++
            d = d.minusDays(1)
        }
        return n
    }

    /**
     * includeToday : la journée en cours compte dans la moyenne (le soir, elle est presque complète).
     * Le matin, on l'ignore pour ne pas fausser la moyenne.
     */
    fun report(ctx: Context, includeToday: Boolean = LocalTime.now().hour >= 18): ScreenReport? {
        val today = LocalDate.now()
        fun window(from: Int) = (from..from + 6).mapNotNull { value(ctx, today.minusDays(it.toLong())) }

        var start = if (includeToday) 0 else 1
        var cur = window(start)
        if (cur.isEmpty()) {
            start = 0
            cur = window(0)
        }
        if (cur.isEmpty()) return null
        val prev = window(start + 7)

        val avg = cur.sum() / cur.size
        val prevAvg = if (prev.size >= 3) prev.sum() / prev.size else null
        val pct = prevAvg?.let { ((avg - it) * 100.0 / it).roundToInt() }

        // moyenne de départ : fixée une fois, dès qu'on a au moins 3 jours de données
        var base = Store.baselineMs(ctx)
        if (base <= 0L && cur.size >= 3) {
            base = avg
            Store.setBaselineMs(ctx, base)
        }
        val since = if (base > 0L) ((avg - base) * 100.0 / base).roundToInt() else null

        val goalMin = Store.goalMinutes(ctx)
        return ScreenReport(
            avgMs = avg,
            prevAvgMs = prevAvg,
            changePct = pct,
            baselineMs = base,
            sincePct = since,
            daysCounted = cur.size,
            todayMs = value(ctx, today) ?: 0L,
            yesterdayMs = value(ctx, today.minusDays(1)),
            streak = streak(ctx, goalMin * 60_000L),
            goalMin = goalMin
        )
    }
}

object ReportMessages {
    /**
     * Bilan du soir : où tu en es par rapport à ton objectif, et par rapport à hier.
     * Exemple : « Tu as passé 2 h 10 sur ton téléphone aujourd'hui, soit 72 % de ton objectif
     * (3 h 00). Objectif respecté. C'est 12 % de moins qu'hier. »
     */
    fun evening(ctx: Context, r: ScreenReport): String {
        val name = Store.getName(ctx)
        val p = if (name.isBlank()) "" else "$name, "
        val sb = StringBuilder()

        if (r.todayMs > 0L) {
            val goalMs = r.goalMin * 60_000L
            val pct = if (goalMs > 0L) (r.todayMs * 100 / goalMs).toInt() else 0
            sb.append("${p}tu as passé ${formatMinutes((r.todayMs / 60_000L).toInt())} sur ton téléphone aujourd'hui, ")
            sb.append("soit $pct % de ton objectif (${formatMinutes(r.goalMin)}). ")
            sb.append(
                when {
                    pct <= 100 -> "Objectif respecté. "
                    pct <= 120 -> "Tu en es proche. "
                    else -> "Tu dépasses ton objectif de ${pct - 100} %. "
                }
            )
            val y = r.yesterdayMs
            if (y != null && y > 0L) {
                val d = ((r.todayMs - y) * 100.0 / y).roundToInt()
                sb.append(
                    when {
                        d < 0 -> "C'est ${-d} % de moins qu'hier. "
                        d > 0 -> "C'est $d % de plus qu'hier. "
                        else -> "C'est identique à hier. "
                    }
                )
            }
        } else {
            sb.append("${p}ta moyenne est de ${formatMinutes((r.avgMs / 60_000L).toInt())} par jour. ")
        }

        if (r.streak >= 2) sb.append("${r.streak} jours de suite sous ton objectif.")
        return sb.toString().trim().replaceFirstChar { it.uppercase() }
    }
}

object ReportScheduler {
    private const val REQ = 4242

    private fun pending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, REQ, Intent(ctx, ReportReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    private fun todayAt(hour: Int): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    /** Programme le prochain bilan à l'heure choisie (21 h par défaut). */
    fun schedule(ctx: Context) {
        val c = todayAt(Store.reportHour(ctx))
        if (c.timeInMillis <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pending(ctx))
    }

    /** Envoie le bilan s'il est l'heure et qu'il n'a pas encore été envoyé aujourd'hui. */
    fun sendIfDue(ctx: Context) {
        val today = LocalDate.now().toString()
        if (Store.lastReportDate(ctx) == today) return
        if (System.currentTimeMillis() < todayAt(Store.reportHour(ctx)).timeInMillis) return
        if (sendNow(ctx)) Store.setLastReportDate(ctx, today)
    }

    /** Envoie le bilan tout de suite (aussi utilisé par le bouton « Tester »). */
    fun sendNow(ctx: Context): Boolean {
        if (!UsageStatsHelper.hasPermission(ctx)) return false
        ScreenHistory.refresh(ctx)
        val r = ScreenHistory.report(ctx, includeToday = true) ?: return false
        Notifier.send(ctx, Notifier.ID_REPORT, ReportMessages.evening(ctx, r), Notifier.CH_REPORT, "Ton bilan du jour")
        return true
    }
}

class ReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        try {
            ReportScheduler.sendIfDue(context)
        } catch (e: Exception) {
            // jamais de crash
        }
        ReportScheduler.schedule(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        ReportScheduler.schedule(context)
    }
}
