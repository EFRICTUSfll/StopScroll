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
    val avgMs: Long,
    val prevAvgMs: Long?,
    val changePct: Int?,
    val baselineMs: Long,
    val sincePct: Int?,
    val daysCounted: Int,
    val todayMs: Long,
    val streak: Int,
    val goalMin: Int,
    val yesterdayMs: Long? = null
)

/** Historique du temps d'écran jour par jour, conservé par l'app. */
object ScreenHistory {

    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_history", Context.MODE_PRIVATE)
    private fun key(d: LocalDate) = "ms_$d"

    private fun value(ctx: Context, d: LocalDate): Long? {
        val v = p(ctx).getLong(key(d), -1L)
        return if (v > 0) v else null
    }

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
            streak = streak(ctx, goalMin * 60_000L),
            goalMin = goalMin,
            yesterdayMs = value(ctx, today.minusDays(1))
        )
    }
}

object ReportMessages {
    /**
     * Bilan du soir : temps d'écran du jour, en % de l'objectif, comparé à hier.
     * Ex. : « Aujourd'hui tu as passé 2 h 10 sur ton téléphone, soit 72 % de ton objectif (3 h 00).
     * C'est 15 % de moins qu'hier. Tu es bien sous ton objectif. »
     */
    fun evening(ctx: Context, r: ScreenReport): String {
        val name = Store.getName(ctx)
        val todayMin = (r.todayMs / 60_000L).toInt()
        val goal = r.goalMin.coerceAtLeast(1)
        val pctGoal = (todayMin * 100.0 / goal).roundToInt()

        val sb = StringBuilder()
        sb.append(if (name.isBlank()) "Aujourd'hui" else "$name, aujourd'hui")
        sb.append(" tu as passé ${formatMinutes(todayMin)} sur ton téléphone, soit $pctGoal % de ton objectif (${formatMinutes(goal)}).")

        val y = r.yesterdayMs
        if (y != null && y > 0) {
            val d = ((r.todayMs - y) * 100.0 / y).roundToInt()
            sb.append(
                when {
                    d < 0 -> " C'est ${-d} % de moins qu'hier."
                    d > 0 -> " C'est $d % de plus qu'hier."
                    else -> " C'est autant qu'hier."
                }
            )
        }

        sb.append(
            when {
                pctGoal <= 80 -> " Tu es bien sous ton objectif."
                pctGoal <= 100 -> " Tu restes dans ton objectif, de justesse."
                pctGoal <= 125 -> " Tu as légèrement dépassé, tu en es proche."
                else -> " Objectif dépassé. Demain, on recommence."
            }
        )
        return sb.toString()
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

    fun schedule(ctx: Context) {
        val c = todayAt(Store.reportHour(ctx))
        if (c.timeInMillis <= System.currentTimeMillis()) c.add(Calendar.DAY_OF_YEAR, 1)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, c.timeInMillis, pending(ctx))
    }

    fun sendIfDue(ctx: Context) {
        val today = LocalDate.now().toString()
        if (Store.lastReportDate(ctx) == today) return
        if (System.currentTimeMillis() < todayAt(Store.reportHour(ctx)).timeInMillis) return
        if (sendNow(ctx)) Store.setLastReportDate(ctx, today)
    }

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
        }
        ReportScheduler.schedule(context)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        ReportScheduler.schedule(context)
    }
}
