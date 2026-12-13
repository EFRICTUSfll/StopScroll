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

    /** Autorisation système d'accès aux statistiques d'usage (sans tenir compte de l'accord dans l'app). */
    fun systemHasUsagePermission(ctx: Context): Boolean {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = ops.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            ctx.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /**
     * Les statistiques ne sont lues qu'avec l'autorisation système ET l'accord explicite donné dans l'app
     * (écran de divulgation). Sans accord, toute l'app se comporte comme si l'accès était refusé.
     */
    fun hasPermission(ctx: Context): Boolean = Consent.hasUsage(ctx) && systemHasUsagePermission(ctx)

    /** Ouvre les réglages Android, après la divulgation si l'accord n'a pas encore été donné. */
    fun openUsageSettings(ctx: Context) {
        if (Consent.hasUsage(ctx)) launchUsageSettings(ctx) else Overlays.show(Overlay.DISCLOSURE_USAGE)
    }

    fun launchUsageSettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Ouvre les réglages d'accessibilité, après la divulgation si l'accord n'a pas encore été donné. */
    fun openAccessibilitySettings(ctx: Context) {
        if (Consent.hasAccessibility(ctx)) launchAccessibilitySettings(ctx) else Overlays.show(Overlay.DISCLOSURE_A11Y)
    }

    fun launchAccessibilitySettings(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Service activé dans les réglages Android (sans tenir compte de l'accord dans l'app). */
    fun systemAccessibilityEnabled(ctx: Context): Boolean {
        val enabled = Settings.Secure.getString(
            ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(":").any { it.contains(ctx.packageName) && it.contains("BlockerService") }
    }

    /** Le blocage n'est considéré actif que si le service est activé ET que l'accord a été donné. */
    fun isAccessibilityEnabled(ctx: Context): Boolean =
        Consent.hasAccessibility(ctx) && systemAccessibilityEnabled(ctx)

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
