package com.stopscroll.app

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.Settings

data class ScreenTimeProjection(
    val hoursPerDay: Double,
    val hoursPerYear: Double,
    val daysPerYear: Double,
    val hoursOver20Years: Double,
    val daysOver20Years: Double,
    val yearsOver20Years: Double
)

object UsageStatsHelper {

    // minSdk 29 requis pour unsafeCheckOpNoThrow
    fun hasPermission(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun openAccessibilitySettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun isAccessibilityEnabled(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(":").any { it.contains(ctx.packageName) && it.contains("BlockerService") }
    }

    /** Temps d'écran moyen par jour sur les `days` derniers jours (en heures). */
    fun averageDailyHours(ctx: Context, days: Int = 7): Double {
        val usm = ctx.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val end = System.currentTimeMillis()
        val start = end - days * 24L * 3_600_000L
        val totalMs = usm.queryAndAggregateUsageStats(start, end)
            .values.sumOf { it.totalTimeInForeground }
        return totalMs / 3_600_000.0 / days
    }

    fun project(hoursPerDay: Double): ScreenTimeProjection {
        val year = hoursPerDay * 365
        val twenty = year * 20
        return ScreenTimeProjection(
            hoursPerDay = hoursPerDay,
            hoursPerYear = year,
            daysPerYear = year / 24,
            hoursOver20Years = twenty,
            daysOver20Years = twenty / 24,
            yearsOver20Years = twenty / 24 / 365
        )
    }
}

/** Compteur de blocages, stocké sur le téléphone. */
object BlockStats {
    private const val PREFS = "stopscroll_stats"

    fun increment(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        val todayCount = if (p.getString("day", "") == today) p.getInt("today", 0) + 1 else 1
        p.edit()
            .putString("day", today)
            .putInt("today", todayCount)
            .putInt("total", p.getInt("total", 0) + 1)
            .apply()
    }

    fun today(ctx: Context): Int {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now().toString()
        return if (p.getString("day", "") == today) p.getInt("today", 0) else 0
    }

    fun total(ctx: Context): Int =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt("total", 0)
}
