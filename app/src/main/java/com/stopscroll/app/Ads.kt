package com.stopscroll.app

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
 * - Les identifiants viennent de la configuration de build (BuildConfig) : identifiants de TEST de Google
 *   en debug, identifiants réels fournis par l'environnement en release. Rien n'est écrit en dur ici.
 * - Rien n'est initialisé ni chargé tant que le consentement publicitaire (UMP) ne l'autorise pas :
 *   voir AdConsent. Tant que [ready] est faux, aucune demande de pub n'est envoyée.
 * - Formats : bannières et pub récompensée (déblocages). Pub plein écran désactivée par défaut.
 */
object Ads {
    /** Mets false pour couper toutes les pubs d'un coup. */
    const val ENABLED = true

    /** Pub plein écran : désactivée par défaut. */
    const val INTERSTITIAL_ENABLED = false

    val REWARDED_UNIT: String = BuildConfig.ADMOB_REWARDED_ID
    val BANNER_UNIT: String = BuildConfig.ADMOB_BANNER_ID
    val INTERSTITIAL_UNIT: String = BuildConfig.ADMOB_INTERSTITIAL_ID

    const val INTERSTITIAL_COOLDOWN_MS = 10 * 60_000L

    /** Vrai seulement quand le consentement autorise les pubs et que le SDK est lancé. */
    var ready by mutableStateOf(false)
        private set

    private var rewarded: RewardedAd? = null
    private var loading = false
    private var started = false

    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false
    private var lastInterstitialAt = 0L

    /** À appeler uniquement quand canRequestAds() est vrai. */
    fun init(ctx: Context) {
        if (!ENABLED) return
        val app = ctx.applicationContext
        ready = true
        if (started) {
            loadRewarded(app)
            return
        }
        started = true
        lastInterstitialAt = System.currentTimeMillis()
        MobileAds.initialize(app) {
            Handler(Looper.getMainLooper()).post {
                loadRewarded(app)
                if (INTERSTITIAL_ENABLED) loadInterstitial(app)
            }
        }
    }

    /** Le consentement n'autorise plus les pubs : on les retire. */
    fun disable() {
        ready = false
        rewarded = null
        interstitial = null
    }

    fun loadRewarded(ctx: Context) {
        if (!ENABLED || !ready || loading || rewarded != null) return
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

    fun rewardedReady(): Boolean = ENABLED && ready && rewarded != null

    /** Affiche la pub ; onResult(true) seulement si l'utilisateur l'a regardée jusqu'au bout. */
    fun showRewarded(activity: Activity, onResult: (Boolean) -> Unit) {
        val ad = rewarded
        if (ad == null || !ready) {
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
        if (!ENABLED || !INTERSTITIAL_ENABLED || !ready || loadingInterstitial || interstitial != null) return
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

    fun maybeShowInterstitial(activity: Activity) {
        if (!ENABLED || !INTERSTITIAL_ENABLED || !ready) return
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

/** Bannière : n'apparaît (et ne charge) que si le consentement autorise les pubs. */
@Composable
fun BannerAd(modifier: Modifier = Modifier) {
    if (!Ads.ENABLED || !Ads.ready) return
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
