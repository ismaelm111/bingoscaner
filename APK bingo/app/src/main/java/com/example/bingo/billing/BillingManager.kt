package com.example.bingo.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.example.bingo.data.SharedPreferencesBingoStorage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

enum class BillingFeedback {
    PURCHASE_SUCCESS,
    PURCHASE_PENDING,
    PURCHASE_RESTORED,
    NO_PURCHASES_FOUND,
    STORE_UNAVAILABLE,
    PURCHASE_ERROR
}

/**
 * Gestiona la compra única "Quitar anuncios" (ID de producto: "remove_ads")
 * mediante Google Play Billing Library 7.x.
 */
object BillingManager : PurchasesUpdatedListener {

    // Debe coincidir exactamente con el ID del producto integrado creado en Google Play Console
    const val PRODUCT_ID_REMOVE_ADS = "remove_ads"

    private val initialized = AtomicBoolean(false)
    private var billingClient: BillingClient? = null
    private var storage: SharedPreferencesBingoStorage? = null
    private var removeAdsProductDetails: ProductDetails? = null

    private val _isAdFree = MutableStateFlow(false)
    val isAdFree: StateFlow<Boolean> = _isAdFree.asStateFlow()

    private val _formattedPrice = MutableStateFlow<String?>(null)
    val formattedPrice: StateFlow<String?> = _formattedPrice.asStateFlow()

    private val _feedback = MutableStateFlow<BillingFeedback?>(null)
    val feedback: StateFlow<BillingFeedback?> = _feedback.asStateFlow()

    fun initialize(context: Context) {
        val appContext = context.applicationContext
        if (storage == null) {
            storage = SharedPreferencesBingoStorage(appContext)
            _isAdFree.value = storage?.loadAdFree() ?: false
        }

        if (!initialized.compareAndSet(false, true)) {
            if (billingClient?.isReady == true) {
                queryExistingPurchases(notifyIfEmpty = false)
            }
            return
        }

        val client = BillingClient.newBuilder(appContext)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .build()

        billingClient = client
        connectAndQuery()
    }

    private fun connectAndQuery() {
        val client = billingClient ?: return
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(billingResult: BillingResult) {
                if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryProductDetails()
                    queryExistingPurchases(notifyIfEmpty = false)
                }
            }

            override fun onBillingServiceDisconnected() {
                // Se reconectará automáticamente cuando el usuario intente comprar o restaurar
            }
        })
    }

    private fun queryProductDetails() {
        val client = billingClient ?: return
        if (!client.isReady) return

        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PRODUCT_ID_REMOVE_ADS)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(listOf(product))
            .build()

        client.queryProductDetailsAsync(params) { billingResult, productDetailsList ->
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val details = productDetailsList.firstOrNull { it.productId == PRODUCT_ID_REMOVE_ADS }
                removeAdsProductDetails = details
                _formattedPrice.value = details?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
    }

    fun launchRemoveAdsPurchase(activity: Activity?) {
        if (activity == null) return
        val client = billingClient
        if (client == null || !client.isReady) {
            connectAndQuery()
            _feedback.value = BillingFeedback.STORE_UNAVAILABLE
            return
        }

        val details = removeAdsProductDetails
        if (details == null) {
            queryProductDetails()
            _feedback.value = BillingFeedback.STORE_UNAVAILABLE
            return
        }

        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(details)
            .build()

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()

        val result = client.launchBillingFlow(activity, flowParams)
        if (result.responseCode != BillingClient.BillingResponseCode.OK &&
            result.responseCode != BillingClient.BillingResponseCode.USER_CANCELED
        ) {
            _feedback.value = BillingFeedback.PURCHASE_ERROR
        }
    }

    fun restorePurchases() {
        val client = billingClient
        if (client == null || !client.isReady) {
            connectAndQuery()
            _feedback.value = BillingFeedback.STORE_UNAVAILABLE
            return
        }
        queryExistingPurchases(notifyIfEmpty = true)
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    private fun queryExistingPurchases(notifyIfEmpty: Boolean) {
        val client = billingClient ?: return
        if (!client.isReady) return

        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()

        client.queryPurchasesAsync(params) { billingResult, purchases ->
            if (billingResult.responseCode != BillingClient.BillingResponseCode.OK) {
                if (notifyIfEmpty) _feedback.value = BillingFeedback.STORE_UNAVAILABLE
                return@queryPurchasesAsync
            }

            val owned = purchases.any { purchase ->
                purchase.products.contains(PRODUCT_ID_REMOVE_ADS) &&
                    purchase.purchaseState == Purchase.PurchaseState.PURCHASED
            }

            if (owned) {
                purchases.forEach { acknowledgeIfNeeded(it) }
                setAdFreeUnlocked(true)
                if (notifyIfEmpty) _feedback.value = BillingFeedback.PURCHASE_RESTORED
            } else {
                if (notifyIfEmpty) _feedback.value = BillingFeedback.NO_PURCHASES_FOUND
            }
        }
    }

    override fun onPurchasesUpdated(billingResult: BillingResult, purchases: MutableList<Purchase>?) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                purchases?.forEach { purchase ->
                    if (purchase.products.contains(PRODUCT_ID_REMOVE_ADS)) {
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> {
                                acknowledgeIfNeeded(purchase)
                                setAdFreeUnlocked(true)
                                _feedback.value = BillingFeedback.PURCHASE_SUCCESS
                            }
                            Purchase.PurchaseState.PENDING -> {
                                _feedback.value = BillingFeedback.PURCHASE_PENDING
                            }
                            else -> Unit
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                setAdFreeUnlocked(true)
                _feedback.value = BillingFeedback.PURCHASE_RESTORED
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> Unit
            else -> {
                _feedback.value = BillingFeedback.PURCHASE_ERROR
            }
        }
    }

    private fun acknowledgeIfNeeded(purchase: Purchase) {
        if (purchase.isAcknowledged) return
        val client = billingClient ?: return
        val params = AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        client.acknowledgePurchase(params) { /* Confirmación completada */ }
    }

    private fun setAdFreeUnlocked(unlocked: Boolean) {
        _isAdFree.value = unlocked
        storage?.saveAdFree(unlocked)
    }
}
