package com.example.bingo.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.example.bingo.BuildConfig
import com.example.bingo.billing.BillingManager
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import java.util.concurrent.atomic.AtomicBoolean

object AdMobManager {

    // Intervalo mínimo entre anuncios intersticiales (3 minutos) para buena experiencia y cumplimiento de políticas
    private const val INTERSTITIAL_COOLDOWN_MS = 180_000L

    private val initialized = AtomicBoolean(false)
    private val isLoadingInterstitial = AtomicBoolean(false)
    private var interstitialAd: InterstitialAd? = null
    private var lastInterstitialShownAtMs: Long = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    fun initialize(context: Context) {
        if (!initialized.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        Thread {
            try {
                MobileAds.initialize(appContext) {
                    mainHandler.post {
                        preloadInterstitial(appContext)
                    }
                }
            } catch (_: Exception) {
                initialized.set(false)
            }
        }.start()
    }

    fun preloadInterstitial(context: Context) {
        if (BillingManager.isAdFree.value) return
        if (interstitialAd != null || !isLoadingInterstitial.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        val adRequest = AdRequest.Builder().build()

        InterstitialAd.load(
            appContext,
            BuildConfig.ADMOB_INTERSTITIAL_ID,
            adRequest,
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                    isLoadingInterstitial.set(false)
                }

                override fun onAdFailedToLoad(loadAdError: LoadAdError) {
                    interstitialAd = null
                    isLoadingInterstitial.set(false)
                }
            }
        )
    }

    /**
     * Muestra el anuncio intersticial si está cargado y pasó el tiempo mínimo de espera.
     * Siempre ejecuta [onContinue] para no bloquear nunca la navegación del usuario.
     */
    fun showInterstitialIfReady(
        activity: Activity?,
        onContinue: () -> Unit
    ) {
        if (BillingManager.isAdFree.value) {
            onContinue()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val elapsed = now - lastInterstitialShownAtMs
        val ad = interstitialAd

        if (activity == null || activity.isFinishing || ad == null || (lastInterstitialShownAtMs != 0L && elapsed < INTERSTITIAL_COOLDOWN_MS)) {
            if (activity != null && ad == null) {
                preloadInterstitial(activity)
            }
            onContinue()
            return
        }

        interstitialAd = null
        lastInterstitialShownAtMs = now
        val appContext = activity.applicationContext

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                preloadInterstitial(appContext)
                onContinue()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                preloadInterstitial(appContext)
                onContinue()
            }
        }

        ad.show(activity)
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
