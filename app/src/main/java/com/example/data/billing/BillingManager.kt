package com.example.data.billing

import android.app.Activity
import android.content.Context
import android.util.Log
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "AnglerBilling"
private const val PREFS_PAYWALL = "angleriq_paywall_prefs"
private const val KEY_PAYWALL_ENABLED = "paywall_enabled_override"
private const val KEY_CACHED_IS_PRO = "cached_is_pro"
private const val KEY_CACHED_PLAN_LABEL = "cached_plan_label"
private const val KEY_CACHED_PRO_VERIFIED_AT = "cached_pro_verified_at_ms"
private const val OFFLINE_PRO_GRACE_MS = 30L * 24 * 60 * 60 * 1000 // 30 days offline grace window

/**
 * Central monetization configuration.
 * Keep DEFAULT_PAYWALL_ENABLED = false while offering AnglerIQ free.
 * Flip to true (or toggle in the in-app Paywall Controls) when ready to enforce Pro gates.
 */
object PaywallConfig {
  const val DEFAULT_PAYWALL_ENABLED: Boolean = true

  // Configure these exact Product IDs in Google Play Console -> Monetize -> Products
  const val PRODUCT_PRO_MONTHLY: String = "angleriq_pro_monthly"
  const val PRODUCT_PRO_ANNUAL: String = "angleriq_pro_annual"
  const val PRODUCT_PRO_LIFETIME: String = "angleriq_pro_lifetime"
}

enum class ProFeature(
  val title: String,
  val benefit: String,
) {
  SPOT_INTEL_AND_STOCKING(
    title = "Spot Intel & Stocking Reports",
    benefit = "Per-waterbody species lists, bite windows, water telemetry & state hatchery reports.",
  ),
  AI_GUIDE_AND_VISION(
    title = "AI Fishing Guide & Fish Vision ID",
    benefit = "Hands-free voice guide plus instant camera species, length & lure detection.",
  ),
  EXTENDED_10_DAY_PLANNER(
    title = "10-Day Bite & Tide Planner",
    benefit = "Full 10-day barometric pressure, solunar peaks, river CFS & tide scrubber.",
  ),
  HAZARD_RADAR_ALERTS(
    title = "Squall, Lightning & Compass Radar",
    benefit = "Customizable storm perimeter alerts and live return-to-ramp magnetic compass.",
  ),
  DATA_EXPORT(
    title = "Vault CSV & JSON Exports",
    benefit = "Export your complete catch log and environmental telemetry anytime.",
  ),
  SMART_TACKLE_ENGINE(
    title = "Smart Tackle & Top 5 Lure Engine",
    benefit = "Condition-aware top 5 bait picks, retrieve instructions & tacklebox inventory.",
  ),
  OFFLINE_TRIP_PACKS(
    title = "Unlimited Offline Trip Packs",
    benefit = "Download unlimited lake & river map packs for zero-signal trips (1st pack free).",
  ),
}

data class BillingPlanOption(
  val productId: String,
  val title: String,
  val badge: String?,
  val displayPrice: String,
  val periodSummary: String,
  val isSubscription: Boolean,
  val isLiveFromPlayStore: Boolean,
  val productDetails: ProductDetails? = null,
  val offerToken: String? = null,
)

data class BillingUiState(
  val paywallEnabled: Boolean = PaywallConfig.DEFAULT_PAYWALL_ENABLED,
  val isPro: Boolean = false,
  val activePlanLabel: String? = null,
  val isConnecting: Boolean = false,
  val isStoreReady: Boolean = false,
  val plans: List<BillingPlanOption> = defaultReferencePlans(),
  val statusMessage: String? = null,
  val errorMessage: String? = null,
) {
  fun canAccess(feature: ProFeature): Boolean = !paywallEnabled || isPro
}

private fun defaultReferencePlans(): List<BillingPlanOption> =
  listOf(
    BillingPlanOption(
      productId = PaywallConfig.PRODUCT_PRO_ANNUAL,
      title = "Pro Annual",
      badge = "BEST VALUE • SAVE 51%",
      displayPrice = "$34.99",
      periodSummary = "per year • billed annually via Google Play",
      isSubscription = true,
      isLiveFromPlayStore = false,
    ),
    BillingPlanOption(
      productId = PaywallConfig.PRODUCT_PRO_MONTHLY,
      title = "Pro Monthly",
      badge = null,
      displayPrice = "$5.99",
      periodSummary = "per month • cancel anytime in Google Play",
      isSubscription = true,
      isLiveFromPlayStore = false,
    ),
    BillingPlanOption(
      productId = PaywallConfig.PRODUCT_PRO_LIFETIME,
      title = "All-Time Lifetime Unlock",
      badge = "ONE-TIME PAYMENT",
      displayPrice = "$89.99",
      periodSummary = "pay once • unlock every Pro feature forever",
      isSubscription = false,
      isLiveFromPlayStore = false,
    ),
  )

class BillingManager(context: Context) {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_PAYWALL, Context.MODE_PRIVATE)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private fun hasValidOfflineProCache(): Boolean {
    if (!prefs.getBoolean(KEY_CACHED_IS_PRO, false)) return false
    val verifiedAt = prefs.getLong(KEY_CACHED_PRO_VERIFIED_AT, 0L)
    return System.currentTimeMillis() - verifiedAt <= OFFLINE_PRO_GRACE_MS
  }

  private val _state =
    MutableStateFlow(
      BillingUiState(
        paywallEnabled =
          prefs.getBoolean(KEY_PAYWALL_ENABLED, PaywallConfig.DEFAULT_PAYWALL_ENABLED),
        isPro = hasValidOfflineProCache(),
        activePlanLabel =
          if (hasValidOfflineProCache()) prefs.getString(KEY_CACHED_PLAN_LABEL, "AnglerIQ Pro (Offline)")
          else null,
      )
    )
  val state: StateFlow<BillingUiState> = _state.asStateFlow()

  private val productDetailsById = mutableMapOf<String, ProductDetails>()

  private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
    when (billingResult.responseCode) {
      BillingClient.BillingResponseCode.OK -> {
        if (!purchases.isNullOrEmpty()) {
          handlePurchases(purchases)
        }
      }
      BillingClient.BillingResponseCode.USER_CANCELED -> {
        _state.update { it.copy(statusMessage = "Checkout canceled.", errorMessage = null) }
      }
      BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
        restorePurchases()
      }
      else -> {
        val msg = billingResult.debugMessage.ifBlank { "Google Play Billing returned code ${billingResult.responseCode}." }
        Log.w(TAG, "Purchase error: $msg")
        _state.update { it.copy(errorMessage = msg, statusMessage = null) }
      }
    }
  }

  private val billingClient: BillingClient =
    BillingClient.newBuilder(appContext)
      .setListener(purchasesUpdatedListener)
      .enablePendingPurchases(
        PendingPurchasesParams.newBuilder()
          .enableOneTimeProducts()
          .enablePrepaidPlans()
          .build()
      )
      .build()

  init {
    connectAndLoad()
  }

  fun setPaywallEnabled(enabled: Boolean) {
    prefs.edit().putBoolean(KEY_PAYWALL_ENABLED, enabled).apply()
    _state.update {
      it.copy(
        paywallEnabled = enabled,
        statusMessage =
          if (enabled) "Paywall gate enabled. Pro tools now prompt for upgrade."
          else "Paywall gate disabled. All features are free and unlocked.",
        errorMessage = null,
      )
    }
  }

  fun clearFeedback() {
    _state.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun connectAndLoad() {
    if (billingClient.isReady) {
      queryCatalogAndEntitlements()
      return
    }
    _state.update { it.copy(isConnecting = true, errorMessage = null) }
    try {
      billingClient.startConnection(
        object : BillingClientStateListener {
          override fun onBillingSetupFinished(billingResult: BillingResult) {
            if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
              _state.update { it.copy(isConnecting = false, isStoreReady = true) }
              queryCatalogAndEntitlements()
            } else {
              Log.w(TAG, "Billing setup unavailable: ${billingResult.debugMessage}")
              _state.update {
                it.copy(
                  isConnecting = false,
                  isStoreReady = false,
                )
              }
            }
          }

          override fun onBillingServiceDisconnected() {
            _state.update { it.copy(isStoreReady = false, isConnecting = false) }
          }
        }
      )
    } catch (e: Exception) {
      Log.w(TAG, "Failed to start BillingClient", e)
      _state.update { it.copy(isConnecting = false, isStoreReady = false) }
    }
  }

  fun restorePurchases() {
    if (!billingClient.isReady) {
      connectAndLoad()
      _state.update {
        it.copy(statusMessage = "Connecting to Google Play to check your active purchases…")
      }
      return
    }
    queryActivePurchases(announceIfNone = true)
  }

  fun launchPurchase(activity: Activity, plan: BillingPlanOption) {
    if (!billingClient.isReady) {
      connectAndLoad()
      _state.update {
        it.copy(
          errorMessage =
            "Google Play Billing is not connected on this device. Install via Play Store testing track to complete live checkout."
        )
      }
      return
    }
    val details = plan.productDetails ?: productDetailsById[plan.productId]
    if (details == null) {
      _state.update {
        it.copy(
          errorMessage =
            "Product '${plan.productId}' is not active in Google Play Console yet. Create this SKU in Play Console -> Monetize to enable live checkout."
        )
      }
      return
    }

    val productParamsBuilder =
      BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
    if (plan.isSubscription) {
      val offerToken =
        plan.offerToken ?: details.subscriptionOfferDetails?.firstOrNull()?.offerToken
      if (offerToken.isNullOrBlank()) {
        _state.update {
          it.copy(errorMessage = "No active Play Store base plan offer found for ${plan.title}.")
        }
        return
      }
      productParamsBuilder.setOfferToken(offerToken)
    }

    val flowParams =
      BillingFlowParams.newBuilder()
        .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
        .build()
    val result = billingClient.launchBillingFlow(activity, flowParams)
    if (result.responseCode != BillingClient.BillingResponseCode.OK) {
      _state.update {
        it.copy(errorMessage = result.debugMessage.ifBlank { "Unable to open Google Play checkout." })
      }
    }
  }

  private fun queryCatalogAndEntitlements() {
    queryProductCatalog()
    queryActivePurchases(announceIfNone = false)
  }

  private fun queryProductCatalog() {
    val subProducts =
      listOf(PaywallConfig.PRODUCT_PRO_ANNUAL, PaywallConfig.PRODUCT_PRO_MONTHLY).map { id ->
        QueryProductDetailsParams.Product.newBuilder()
          .setProductId(id)
          .setProductType(BillingClient.ProductType.SUBS)
          .build()
      }
    val subParams = QueryProductDetailsParams.newBuilder().setProductList(subProducts).build()
    billingClient.queryProductDetailsAsync(subParams) { result, detailsList ->
      if (result.responseCode == BillingClient.BillingResponseCode.OK) {
        detailsList.forEach { d -> productDetailsById[d.productId] = d }
        rebuildPlanOptions()
      }
    }

    val inAppProducts =
      listOf(
        QueryProductDetailsParams.Product.newBuilder()
          .setProductId(PaywallConfig.PRODUCT_PRO_LIFETIME)
          .setProductType(BillingClient.ProductType.INAPP)
          .build()
      )
    val inAppParams = QueryProductDetailsParams.newBuilder().setProductList(inAppProducts).build()
    billingClient.queryProductDetailsAsync(inAppParams) { result, detailsList ->
      if (result.responseCode == BillingClient.BillingResponseCode.OK) {
        detailsList.forEach { d -> productDetailsById[d.productId] = d }
        rebuildPlanOptions()
      }
    }
  }

  private fun rebuildPlanOptions() {
    val updated =
      defaultReferencePlans().map { ref ->
        val live = productDetailsById[ref.productId] ?: return@map ref
        if (ref.isSubscription) {
          val offer = live.subscriptionOfferDetails?.firstOrNull()
          val phase = offer?.pricingPhases?.pricingPhaseList?.lastOrNull()
          ref.copy(
            displayPrice = phase?.formattedPrice ?: ref.displayPrice,
            isLiveFromPlayStore = true,
            productDetails = live,
            offerToken = offer?.offerToken,
          )
        } else {
          val price = live.oneTimePurchaseOfferDetails?.formattedPrice ?: ref.displayPrice
          ref.copy(
            displayPrice = price,
            isLiveFromPlayStore = true,
            productDetails = live,
          )
        }
      }
    _state.update { it.copy(plans = updated) }
  }

  private fun queryActivePurchases(announceIfNone: Boolean) {
    val subParams =
      QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
    val inAppParams =
      QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()

    var foundSubs: List<Purchase> = emptyList()
    var foundInApp: List<Purchase> = emptyList()
    var subsOk = false
    var inAppOk = false
    var completedCalls = 0

    fun finalizeRestore() {
      completedCalls += 1
      if (completedCalls < 2) return
      val allPurchased =
        (foundSubs + foundInApp).filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
      if (allPurchased.isNotEmpty()) {
        handlePurchases(allPurchased)
      } else if (subsOk && inAppOk) {
        // Only revoke Pro when Google Play explicitly confirmed OK for both queries and found nothing.
        prefs.edit()
          .putBoolean(KEY_CACHED_IS_PRO, false)
          .remove(KEY_CACHED_PLAN_LABEL)
          .apply()
        _state.update {
          it.copy(
            isPro = false,
            activePlanLabel = null,
            statusMessage =
              if (announceIfNone) "No active Google Play subscriptions or lifetime unlocks found."
              else it.statusMessage,
          )
        }
      } else if (announceIfNone) {
        _state.update {
          it.copy(
            statusMessage = "Unable to reach Google Play right now. Keeping cached offline access if active."
          )
        }
      }
    }

    billingClient.queryPurchasesAsync(subParams) { res, list ->
      if (res.responseCode == BillingClient.BillingResponseCode.OK) {
        subsOk = true
        foundSubs = list
      }
      finalizeRestore()
    }
    billingClient.queryPurchasesAsync(inAppParams) { res, list ->
      if (res.responseCode == BillingClient.BillingResponseCode.OK) {
        inAppOk = true
        foundInApp = list
      }
      finalizeRestore()
    }
  }

  private fun handlePurchases(purchases: List<Purchase>) {
    val validPurchased =
      purchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
    if (validPurchased.isEmpty()) {
      val hasPending = purchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
      if (hasPending) {
        _state.update {
          it.copy(
            statusMessage = "Purchase is pending payment confirmation in Google Play.",
            errorMessage = null,
          )
        }
      }
      return
    }

    validPurchased.forEach { purchase ->
      if (!purchase.isAcknowledged) {
        val ackParams =
          AcknowledgePurchaseParams.newBuilder()
            .setPurchaseToken(purchase.purchaseToken)
            .build()
        billingClient.acknowledgePurchase(ackParams) { ackResult ->
          if (ackResult.responseCode != BillingClient.BillingResponseCode.OK) {
            Log.w(TAG, "Failed to acknowledge purchase: ${ackResult.debugMessage}")
          }
        }
      }
    }

    val allSkus = validPurchased.flatMap { it.products }
    val planLabel =
      when {
        PaywallConfig.PRODUCT_PRO_LIFETIME in allSkus -> "All-Time Lifetime Unlock (Active)"
        PaywallConfig.PRODUCT_PRO_ANNUAL in allSkus -> "Pro Annual Subscription (Active)"
        PaywallConfig.PRODUCT_PRO_MONTHLY in allSkus -> "Pro Monthly Subscription (Active)"
        else -> "AnglerIQ Pro (Active)"
      }

    prefs.edit()
      .putBoolean(KEY_CACHED_IS_PRO, true)
      .putString(KEY_CACHED_PLAN_LABEL, planLabel)
      .putLong(KEY_CACHED_PRO_VERIFIED_AT, System.currentTimeMillis())
      .apply()

    scope.launch {
      _state.update {
        it.copy(
          isPro = true,
          activePlanLabel = planLabel,
          statusMessage = "AnglerIQ Pro unlocked via Google Play.",
          errorMessage = null,
        )
      }
    }
  }

  fun destroy() {
    scope.cancel()
    try {
      billingClient.endConnection()
    } catch (_: Exception) {
    }
  }
}
