package com.stopscroll.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

/**
 * Publicités AdMob.
 *
 * IMPORTANT : les identifiants ci-dessous sont des IDs de TEST fournis par Google.
 * Ils affichent de fausses pubs (sans te faire gagner d'argent mais sans risque).
 * Pour gagner de l'argent, remplace-les par TES IDs AdMob (voir le guide), et dans
 * AndroidManifest.xml remplace aussi l'APPLICATION_ID.
 *
 * Les pubs restent légères : bannières + pub récompensée uniquement quand on veut débloquer
 * quelque chose. Les apps concurrentes sont critiquées surtout pour leurs pubs trop nombreuses,
 * donc la pub plein écran au changement d'onglet est désactivée par défaut.
 */
object Ads {
    /** Mets false pour couper toutes les pubs d'un coup. */
    const val ENABLED = true

    /** Pub plein écran quand on change d'onglet (désactivée : trop intrusive). */
    const val INTERSTITIAL_ENABLED = false

    // --- IDs de TEST Google (à remplacer par les tiens) ---
    const val REWARDED_UNIT = "ca-app-pub-3940256099942544/5224354917"
    const val BANNER_UNIT = "ca-app-pub-3940256099942544/9214589741"
    const val INTERSTITIAL_UNIT = "ca-app-pub-3940256099942544/1033173712"

    /** Délai minimum entre deux pubs plein écran. */
    const val INTERSTITIAL_COOLDOWN_MS = 10 * 60_000L

    private var rewarded: RewardedAd? = null
    private var loading = false
    private var started = false

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var lastInterstitialAt = 0L

    fun init(ctx: Context) {
        if (!ENABLED || started) return
        started = true
        lastInterstitialAt = System.currentTimeMillis()   // pas de pub dès l'ouverture
        val app = ctx.applicationContext
        MobileAds.initialize(app) {
            Handler(Looper.getMainLooper()).post {
                loadRewarded(app)
                if (INTERSTITIAL_ENABLED) loadInterstitial(app)
            }
        }
    }

    fun loadRewarded(ctx: Context) {
        if (!ENABLED || loading || rewarded != null) return
        loading = true
        RewardedAd.load(
            ctx.applicationContext,
            REWARDED_UNIT,
            AdRequest.Builder().build(),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewarded = ad
                    loading = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewarded = null
                    loading = false
                }
            }
        )
    }

    fun rewardedReady(): Boolean = ENABLED && rewarded != null

    /** Affiche la pub ; onResult(true) seulement si l'utilisateur l'a regardée jusqu'au bout. */
    fun showRewarded(activity: Activity, onResult: (Boolean) -> Unit) {
        val ad = rewarded
        if (ad == null) {
            onResult(false)
            return
        }
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                rewarded = null
                loadRewarded(activity)
                onResult(earned)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                rewarded = null
                loadRewarded(activity)
                onResult(false)
            }
        }
        ad.show(activity) { earned = true }
    }

    // ---------------- Pub plein écran (désactivée par défaut) ----------------

    fun loadInterstitial(ctx: Context) {
        if (!ENABLED || !INTERSTITIAL_ENABLED || loadingInterstitial || interstitial != null) return
        loadingInterstitial = true
        InterstitialAd.load(
            ctx.applicationContext,
            INTERSTITIAL_UNIT,
            AdRequest.Builder().build(),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitial = ad
                    loadingInterstitial = false
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitial = null
                    loadingInterstitial = false
                }
            }
        )
    }

    /** Affiche une pub plein écran si c'est activé, qu'une est prête et que le délai est passé. */
    fun maybeShowInterstitial(activity: Activity) {
        if (!ENABLED || !INTERSTITIAL_ENABLED) return
        val ad = interstitial
        if (ad == null) {
            loadInterstitial(activity)
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastInterstitialAt < INTERSTITIAL_COOLDOWN_MS) return
        lastInterstitialAt = now
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitial = null
                loadInterstitial(activity)
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitial = null
                loadInterstitial(activity)
            }
        }
        ad.show(activity)
    }
}

fun Context.findActivity(): Activity? {
    var c: Context = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Bannière (accueil, blocage, réglages). */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    if (!Ads.ENABLED) return
    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { c ->
            AdView(c).apply {
                setAdSize(AdSize.BANNER)
                adUnitId = Ads.BANNER_UNIT
                loadAd(AdRequest.Builder().build())
            }
        }
    )
}
