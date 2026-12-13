package com.stopscroll.app

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import java.time.LocalDate
import java.time.ZoneId

/**
 * Pause journalière : un temps libre par jour dans les apps normalement bloquées.
 *
 * - Le temps est CUMULÉ sur l'ensemble des apps ciblées : seul le temps passé au premier plan dans ces apps
 *   compte (jamais celui des autres apps). Ce n'est pas un chronomètre lancé par l'utilisateur.
 * - La mesure vient des événements d'usage d'Android depuis minuit (heure locale) : elle survit aux
 *   redémarrages et se remet à zéro toute seule au changement de jour. L'écran éteint n'est pas compté.
 * - Si la mesure est impossible (accès aux statistiques absent), on bloque par prudence.
 */
object DailyPause {
    const val NOTIF_END = 9101
    const val NOTIF_SESSION = 9102

    fun label(min: Int): String = when (min) {
        60 -> "1 h"
        90 -> "1 h 30"
        else -> "$min min"
    }

    class State(val allowanceMs: Long, val perApp: Map<String, Long>, val measurable: Boolean) {
        val usedMs: Long get() = perApp.values.sum()
        val remainingMs: Long get() = (allowanceMs - usedMs).coerceAtLeast(0L)
        val exhausted: Boolean get() = !measurable || usedMs >= allowanceMs
    }

    private var cacheAt = 0L
    private var cacheDay = ""
    private var cacheTargets: Set<String> = emptySet()
    private var cacheUsage: Map<String, Long> = emptyMap()

    /** État du jour. Les résultats sont gardés quelques secondes pour économiser la batterie. */
    @Synchronized
    fun state(ctx: Context, maxAgeMs: Long = 8_000L): State {
        val allowance = Store.dailyPauseMinutes(ctx) * 60_000L
        if (!UsageStatsHelper.hasPermission(ctx)) return State(allowance, emptyMap(), false)
        val targets = BlockCatalog.load(ctx).watched
        val day = LocalDate.now().toString()
        val now = System.currentTimeMillis()
        if (day != cacheDay || targets != cacheTargets || now - cacheAt > maxAgeMs) {
            cacheUsage = measure(ctx, targets)
            cacheDay = day
            cacheTargets = targets
            cacheAt = now
        }
        return State(allowance, cacheUsage, true)
    }

    /** Temps au premier plan par app ciblée depuis minuit. */
    private fun measure(ctx: Context, targets: Set<String>): Map<String, Long> {
        if (targets.isEmpty()) return emptyMap()
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(start, now)
        val e = UsageEvents.Event()
        val open = HashMap<String, Long>()
        val total = HashMap<String, Long>()

        fun close(pkg: String, t: Long) {
            val s = open.remove(pkg) ?: return
            total[pkg] = (total[pkg] ?: 0L) + (t - s).coerceAtLeast(0L)
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: ""
            when (e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    // Une autre app passe au premier plan : toutes les autres sessions ouvertes sont terminées
                    open.keys.filter { it != pkg }.forEach { close(it, e.timeStamp) }
                    if (pkg in targets && pkg !in open) open[pkg] = e.timeStamp
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> if (pkg in targets) close(pkg, e.timeStamp)
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> open.keys.toList().forEach { close(it, e.timeStamp) }
            }
        }
        // Sessions encore en cours : comptent jusqu'à maintenant
        open.keys.toList().forEach { close(it, now) }
        return total
    }

    /** Notification de fin de temps libre : une seule fois par jour (et par durée choisie). */
    fun notifyEndIfNeeded(ctx: Context, st: State) {
        if (!st.measurable) return
        val key = LocalDate.now().toString() + ":" + Store.dailyPauseMinutes(ctx)
        if (Store.dailyEndNotified(ctx) == key) return
        Store.setDailyEndNotified(ctx, key)

        val apps = st.perApp.entries
            .filter { it.value >= 60_000L }
            .sortedByDescending { it.value }
            .take(4)
            .joinToString(", ") { AppUsageProvider.labelOf(ctx, it.key) + " " + formatDuration(it.value) }
        val name = Store.getName(ctx)
        val prefix = if (name.isBlank()) "" else "$name, "
        val text = prefix + "ton temps de liberté est terminé. Utilisé aujourd'hui : " + formatDuration(st.usedMs) +
            (if (apps.isNotEmpty()) " ($apps)" else "") + ". Le blocage est de retour jusqu'à demain."
        Notifier.send(ctx, NOTIF_END, text.replaceFirstChar { it.uppercase() })
    }
}
