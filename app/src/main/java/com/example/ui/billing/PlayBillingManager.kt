package com.example.ui.billing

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BillingUiState(
    val isConnected: Boolean = false,
    val productPriceLabel: String = "10.00 EGP / month",
    val statusMessage: String = "",
    val hasActivePlayPurchase: Boolean = false
)

/**
 * Google Play Billing integration for MORESDR Pro Monthly (10 EGP / month, 3-day free trial).
 * Uses real BillingClient queries & purchase verification without faking permanent unlocks.
 */
class PlayBillingManager(
    context: Context,
    private val onVerifiedSubscription: (expiryMillis: Long) -> Unit
) : PurchasesUpdatedListener {

    private val _state = MutableStateFlow(BillingUiState())
    val state: StateFlow<BillingUiState> = _state.asStateFlow()

    private var cachedProductDetails: ProductDetails? = null

    private val billingClient: BillingClient = BillingClient.newBuilder(context.applicationContext)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .enablePrepaidPlans()
                .build()
        )
        .build()

    fun startConnection() {
        if (billingClient.isReady) {
            queryProductsAndPurchases()
            return
        }
        billingClient.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                    _state.value = _state.value.copy(
                        isConnected = true,
                        statusMessage = "Google Play Billing connected"
                    )
                    queryProductsAndPurchases()
                } else {
                    _state.value = _state.value.copy(
                        isConnected = false,
                        statusMessage = "Google Play Store unavailable (${result.debugMessage.ifBlank { "Offline / Sideloaded" }})"
                    )
                }
            }

            override fun onBillingServiceDisconnected() {
                _state.value = _state.value.copy(isConnected = false)
            }
        })
    }

    fun queryProductsAndPurchases() {
        if (!billingClient.isReady) {
            startConnection()
            return
        }
        val productList = listOf(
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(PRODUCT_ID_PRO_MONTHLY)
                .setProductType(BillingClient.ProductType.SUBS)
                .build()
        )
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK && detailsList.isNotEmpty()) {
                val pd = detailsList.first()
                cachedProductDetails = pd
                val price = pd.subscriptionOfferDetails?.firstOrNull()
                    ?.pricingPhases?.pricingPhaseList?.lastOrNull()?.formattedPrice ?: "10.00 EGP / month"
                _state.value = _state.value.copy(productPriceLabel = price)
            }
        }
        restorePurchases()
    }

    fun restorePurchases() {
        if (!billingClient.isReady) {
            _state.value = _state.value.copy(
                statusMessage = "Cannot restore: Google Play Billing service is not connected on this device."
            )
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val valid = purchases.firstOrNull {
                    it.products.contains(PRODUCT_ID_PRO_MONTHLY) &&
                        it.purchaseState == Purchase.PurchaseState.PURCHASED
                }
                if (valid != null) {
                    handleVerifiedPurchase(valid)
                } else {
                    _state.value = _state.value.copy(
                        hasActivePlayPurchase = false,
                        statusMessage = "No active Google Play subscription found for this account."
                    )
                }
            }
        }
    }

    fun launchSubscriptionFlow(activity: Activity): Boolean {
        val pd = cachedProductDetails
        val offerToken = pd?.subscriptionOfferDetails?.firstOrNull()?.offerToken
        if (!billingClient.isReady || pd == null || offerToken == null) {
            _state.value = _state.value.copy(
                statusMessage = "Play Store product '$PRODUCT_ID_PRO_MONTHLY' requires Google Play Console release & Play Services."
            )
            return false
        }
        val productDetailsParams = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(pd)
            .setOfferToken(offerToken)
            .build()
        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productDetailsParams))
            .build()
        billingClient.launchBillingFlow(activity, flowParams)
        return true
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        if (result.responseCode == BillingClient.BillingResponseCode.OK && purchases != null) {
            purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
                .forEach { handleVerifiedPurchase(it) }
        } else if (result.responseCode == BillingClient.BillingResponseCode.USER_CANCELED) {
            _state.value = _state.value.copy(statusMessage = "Purchase canceled by user.")
        } else {
            _state.value = _state.value.copy(statusMessage = "Billing status: ${result.debugMessage}")
        }
    }

    private fun handleVerifiedPurchase(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            val ack = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            billingClient.acknowledgePurchase(ack) { ackRes ->
                if (ackRes.responseCode == BillingClient.BillingResponseCode.OK) {
                    grantThirtyDaysFromVerification()
                }
            }
        } else {
            grantThirtyDaysFromVerification()
        }
    }

    private fun grantThirtyDaysFromVerification() {
        val thirtyDaysMs = 30L * 24L * 60L * 60L * 1000L
        onVerifiedSubscription(System.currentTimeMillis() + thirtyDaysMs)
        _state.value = _state.value.copy(
            hasActivePlayPurchase = true,
            statusMessage = "Google Play subscription verified & active."
        )
    }

    fun endConnection() {
        runCatching { billingClient.endConnection() }
    }

    companion object {
        const val PRODUCT_ID_PRO_MONTHLY = "moresdr_pro_monthly"
    }
}
