package com.stopscroll.app

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.android.ump.ConsentDebugSettings
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import java.io.File

/** Écrans plein écran affichés par-dessus l'application (divulgations, mentions légales). */
enum class Overlay { DISCLOSURE_A11Y, DISCLOSURE_USAGE, PUBLISHER, LICENSES, NOTICES }

object Overlays {
    var current by mutableStateOf<Overlay?>(null)

    /** Incrémenté quand un consentement change : force les écrans à relire leur état. */
    var version by mutableIntStateOf(0)

    fun show(o: Overlay) {
        current = o
    }

    fun close() {
        current = null
    }

    fun bump() {
        version += 1
    }
}

/**
 * Accords explicites de l'utilisateur, avec leur date.
 * Sans accord : pas d'analyse d'écran (service d'accessibilité), pas de lecture des statistiques d'usage.
 */
object Consent {
    private fun p(ctx: Context) = ctx.getSharedPreferences("stopscroll_consent", Context.MODE_PRIVATE)

    fun accessibilityAt(ctx: Context): Long = p(ctx).getLong("a11y_at", 0L)
    fun hasAccessibility(ctx: Context): Boolean = accessibilityAt(ctx) > 0L
    fun acceptAccessibility(ctx: Context) =
        p(ctx).edit().putLong("a11y_at", System.currentTimeMillis()).remove("a11y_refused_at").apply()
    fun refuseAccessibility(ctx: Context) =
        p(ctx).edit().putLong("a11y_refused_at", System.currentTimeMillis()).apply()
    fun withdrawAccessibility(ctx: Context) = p(ctx).edit().remove("a11y_at").apply()

    fun usageAt(ctx: Context): Long = p(ctx).getLong("usage_at", 0L)
    fun hasUsage(ctx: Context): Boolean = usageAt(ctx) > 0L
    fun acceptUsage(ctx: Context) =
        p(ctx).edit().putLong("usage_at", System.currentTimeMillis()).remove("usage_refused_at").apply()
    fun refuseUsage(ctx: Context) =
        p(ctx).edit().putLong("usage_refused_at", System.currentTimeMillis()).apply()
    fun withdrawUsage(ctx: Context) = p(ctx).edit().remove("usage_at").apply()
}

/**
 * Consentement publicitaire (Google UMP).
 * Aucune publicité n'est initialisée ni chargée tant que canRequestAds() est faux.
 */
object AdConsent {
    private var gathering = false

    fun start(activity: Activity) {
        val info = UserMessagingPlatform.getConsentInformation(activity)
        // Consentement déjà obtenu lors d'une session précédente
        if (info.canRequestAds()) Ads.init(activity)
        if (gathering) return
        gathering = true

        val params = ConsentRequestParameters.Builder().setTagForUnderAgeOfConsent(false)
        if (BuildConfig.DEBUG) {
            // Mode test : simule l'Espace économique européen (appareil de test requis, voir docs)
            val dbg = ConsentDebugSettings.Builder(activity)
                .setDebugGeography(ConsentDebugSettings.DebugGeography.DEBUG_GEOGRAPHY_EEA)
            if (BuildConfig.UMP_TEST_DEVICE.isNotBlank()) dbg.addTestDeviceHashedId(BuildConfig.UMP_TEST_DEVICE)
            params.setConsentDebugSettings(dbg.build())
        }

        info.requestConsentInfoUpdate(
            activity,
            params.build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { _ -> finish(activity, info) }
            },
            { _ -> finish(activity, info) }
        )
    }

    private fun finish(activity: Activity, info: ConsentInformation) {
        gathering = false
        if (info.canRequestAds()) Ads.init(activity) else Ads.disable()
    }

    fun privacyOptionsRequired(ctx: Context): Boolean =
        UserMessagingPlatform.getConsentInformation(ctx).privacyOptionsRequirementStatus ==
            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED

    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) { _ ->
            val info = UserMessagingPlatform.getConsentInformation(activity)
            if (info.canRequestAds()) Ads.init(activity) else Ads.disable()
        }
    }
}

/** « Effacer toutes mes données » : supprime tous les stockages locaux de l'app. */
object DataWipe {
    fun clearAll(ctx: Context) {
        val app = ctx.applicationContext
        val dir = File(app.applicationInfo.dataDir, "shared_prefs")
        dir.listFiles()
            ?.filter { it.name.endsWith(".xml") }
            ?.forEach { app.deleteSharedPreferences(it.name.removeSuffix(".xml")) }
        runCatching {
            (app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancelAll()
        }
    }
}
