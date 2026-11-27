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
import com.example.BuildConfig
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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
 * DEFAULT_PAYWALL_ENABLED is true for production release; debug builds may override via Dev Controls.
 */
object PaywallConfig {
  const val DEFAULT_PAYWALL_ENABLED: Boolean = true

  // Configure these exact Product IDs in Google Play Console -> Monetize -> Products
  const val PRODUCT_PRO_MONTHLY: String = "angleriq_pro_monthly"
  const val PRODUCT_PRO_ANNUAL: String = "angleriq_pro_annual"
  const val PRODUCT_PRO_LIFETIME: String = "angleriq_pro_lifetime"

  val ALL_PRO_SKUS: Set<String> =
    setOf(PRODUCT_PRO_MONTHLY, PRODUCT_PRO_ANNUAL, PRODUCT_PRO_LIFETIME)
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
    title = "Storm Watch & Return Compass",
    benefit = "Customizable wind/weather perimeter banners and GPS return-to-ramp bearing.",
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
  val autoRenewDisclosure: String?,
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
      badge = "BEST VALUE",
      displayPrice = "—",
      periodSummary = "Annual subscription via Google Play",
      autoRenewDisclosure = "Renews automatically every year until canceled. Cancel anytime in Google Play > Subscriptions.",
      isSubscription = true,
      isLiveFromPlayStore = false,
    ),
    BillingPlanOption(
      productId = PaywallConfig.PRODUCT_PRO_MONTHLY,
      title = "Pro Monthly",
      badge = null,
      displayPrice = "—",
      periodSummary = "Monthly subscription via Google Play",
      autoRenewDisclosure = "Renews automatically every month until canceled. Cancel anytime in Google Play > Subscriptions.",
      isSubscription = true,
      isLiveFromPlayStore = false,
    ),
    BillingPlanOption(
      productId = PaywallConfig.PRODUCT_PRO_LIFETIME,
      title = "All-Time Lifetime Unlock",
      badge = "ONE-TIME PAYMENT",
      displayPrice = "—",
      periodSummary = "Pay once • unlock every Pro feature forever",
      autoRenewDisclosure = null,
      isSubscription = false,
      isLiveFromPlayStore = false,
    ),
  )

class BillingManager(context: Context) {
  private val appContext = context.applicationContext
  private val prefs = appContext.getSharedPreferences(PREFS_PAYWALL, Context.MODE_PRIVATE)
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  private var pendingRestoreAnnounce = false
  @Volatile private var currentObfuscatedAccountId: String? = null

  private fun hasValidOfflineProCache(): Boolean {
    if (!prefs.getBoolean(KEY_CACHED_IS_PRO, false)) return false
    val verifiedAt = prefs.getLong(KEY_CACHED_PRO_VERIFIED_AT, 0L)
    if (verifiedAt <= 0L) return false
    val now = System.currentTimeMillis()
    // Reject negative elapsed time (clock rolled back) or expired 30-day grace window
    return now >= verifiedAt && (now - verifiedAt) <= OFFLINE_PRO_GRACE_MS
  }

  private fun initialPaywallEnabled(): Boolean =
    if (BuildConfig.DEBUG) prefs.getBoolean(KEY_PAYWALL_ENABLED, PaywallConfig.DEFAULT_PAYWALL_ENABLED)
    else PaywallConfig.DEFAULT_PAYWALL_ENABLED

  private val _state =
    MutableStateFlow(
      BillingUiState(
        paywallEnabled = initialPaywallEnabled(),
        isPro = hasValidOfflineProCache(),
        activePlanLabel =
          if (hasValidOfflineProCache()) prefs.getString(KEY_CACHED_PLAN_LABEL, "Angler Command Pro (Offline)")
          else null,
      )
    )
  val state: StateFlow<BillingUiState> = _state.asStateFlow()

  private val productDetailsById = mutableMapOf<String, ProductDetails>()

  private val purchasesUpdatedListener = PurchasesUpdatedListener { billingResult, purchases ->
    scope.launch {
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
          Log.w(TAG, "Purchase error (${billingResult.responseCode}): ${billingResult.debugMessage}")
          _state.update {
            it.copy(
              errorMessage = "Unable to complete Google Play checkout right now. Please try again.",
              statusMessage = null,
            )
          }
        }
      }
    }
  }

  private val billingClient: BillingClient =
    BillingClient.newBuilder(appContext)
      .setListener(purchasesUpdatedListener)
      .enablePendingPurchases(
        PendingPurchasesParams.newBuilder()
          .enableOneTimeProducts()
          .build()
      )
      .enableAutoServiceReconnection()
      .build()

  init {
    connectAndLoad()
  }

  fun setUserUid(uid: String?) {
    currentObfuscatedAccountId =
      uid?.takeIf { it.isNotBlank() }?.let { raw ->
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        digest.joinToString("") { "%02x".format(it) }.take(64)
      }
  }

  fun setPaywallEnabled(enabled: Boolean) {
    if (!BuildConfig.DEBUG) return
    prefs.edit().putBoolean(KEY_PAYWALL_ENABLED, enabled).apply()
    _state.update {
      it.copy(
        paywallEnabled = enabled,
        statusMessage =
          if (enabled) "Paywall gate enabled. Pro tools now prompt for upgrade."
          else "Paywall gate disabled (Debug only).",
        errorMessage = null,
      )
    }
  }

  fun clearFeedback() {
    _state.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun refreshEntitlementsOnResume() {
    // Re-evaluate 30-day offline grace window in case process stayed alive past expiry
    if (_state.value.isPro && !hasValidOfflineProCache() && !billingClient.isReady) {
      _state.update { it.copy(isPro = false, activePlanLabel = null) }
    }
    if (billingClient.isReady) {
      queryActivePurchases(announceIfNone = false)
    } else if (!_state.value.isConnecting) {
      connectAndLoad()
    }
  }

  fun connectAndLoad() {
    if (billingClient.isReady) {
      queryCatalogAndEntitlements()
      return
    }
    if (_state.value.isConnecting) return
    _state.update { it.copy(isConnecting = true, errorMessage = null) }
    try {
      billingClient.startConnection(
        object : BillingClientStateListener {
          override fun onBillingSetupFinished(billingResult: BillingResult) {
            scope.launch {
              if (billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                _state.update { it.copy(isConnecting = false, isStoreReady = true) }
                val announce = pendingRestoreAnnounce
                pendingRestoreAnnounce = false
                queryProductCatalog()
                queryActivePurchases(announceIfNone = announce)
              } else {
                Log.w(TAG, "Billing setup unavailable (${billingResult.responseCode}): ${billingResult.debugMessage}")
                val announce = pendingRestoreAnnounce
                pendingRestoreAnnounce = false
                _state.update {
                  it.copy(
                    isConnecting = false,
                    isStoreReady = false,
                    statusMessage =
                      if (announce) "Google Play Store is unavailable on this device right now."
                      else it.statusMessage,
                  )
                }
              }
            }
          }

          override fun onBillingServiceDisconnected() {
            scope.launch {
              _state.update { it.copy(isStoreReady = false, isConnecting = false) }
            }
          }
        }
      )
    } catch (e: Exception) {
      Log.w(TAG, "Failed to start BillingClient", e)
      pendingRestoreAnnounce = false
      _state.update { it.copy(isConnecting = false, isStoreReady = false) }
    }
  }

  fun restorePurchases() {
    if (!billingClient.isReady) {
      pendingRestoreAnnounce = true
      connectAndLoad()
      _state.update {
        it.copy(statusMessage = "Connecting to Google Play to check your active purchases…", errorMessage = null)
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
          errorMessage = "Google Play is not ready yet. Please try again in a moment."
        )
      }
      return
    }
    val details = plan.productDetails ?: productDetailsById[plan.productId]
    if (details == null || !plan.isLiveFromPlayStore) {
      Log.w(TAG, "Product details unavailable for ${plan.productId}")
      _state.update {
        it.copy(
          errorMessage = "This plan is currently unavailable from Google Play. Please try again shortly."
        )
      }
      return
    }

    val productParamsBuilder =
      BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details)
    if (plan.isSubscription) {
      val offerToken =
        plan.offerToken ?: selectSubscriptionOffer(details)?.offerToken
      if (offerToken.isNullOrBlank()) {
        _state.update {
          it.copy(errorMessage = "No active subscription offer found for ${plan.title}.")
        }
        return
      }
      productParamsBuilder.setOfferToken(offerToken)
    }

    val flowBuilder =
      BillingFlowParams.newBuilder()
        .setProductDetailsParamsList(listOf(productParamsBuilder.build()))
    currentObfuscatedAccountId?.let { flowBuilder.setObfuscatedAccountId(it) }

    val result = billingClient.launchBillingFlow(activity, flowBuilder.build())
    if (result.responseCode != BillingClient.BillingResponseCode.OK) {
      Log.w(TAG, "launchBillingFlow failed (${result.responseCode}): ${result.debugMessage}")
      _state.update {
        it.copy(errorMessage = "Unable to open Google Play checkout right now.")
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
    billingClient.queryProductDetailsAsync(subParams) { result, queryProductDetailsResult ->
      scope.launch {
        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
          queryProductDetailsResult.productDetailsList.forEach { d -> productDetailsById[d.productId] = d }
          rebuildPlanOptions()
        }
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
    billingClient.queryProductDetailsAsync(inAppParams) { result, queryProductDetailsResult ->
      scope.launch {
        if (result.responseCode == BillingClient.BillingResponseCode.OK) {
          queryProductDetailsResult.productDetailsList.forEach { d -> productDetailsById[d.productId] = d }
          rebuildPlanOptions()
        }
      }
    }
  }

  private fun selectSubscriptionOffer(details: ProductDetails): ProductDetails.SubscriptionOfferDetails? {
    val offers = details.subscriptionOfferDetails ?: return null
    // Prefer standard base-plan offer (offerId == null) unless a specific promo offer is selected
    return offers.firstOrNull { it.offerId == null } ?: offers.firstOrNull()
  }

  private fun rebuildPlanOptions() {
    val monthlyDetails = productDetailsById[PaywallConfig.PRODUCT_PRO_MONTHLY]
    val annualDetails = productDetailsById[PaywallConfig.PRODUCT_PRO_ANNUAL]
    val monthlyMicros =
      monthlyDetails?.let { selectSubscriptionOffer(it)?.pricingPhases?.pricingPhaseList?.lastOrNull()?.priceAmountMicros }
    val annualMicros =
      annualDetails?.let { selectSubscriptionOffer(it)?.pricingPhases?.pricingPhaseList?.lastOrNull()?.priceAmountMicros }

    val savingsPercent: Int? =
      if (monthlyMicros != null && annualMicros != null && monthlyMicros > 0L) {
        val yearlyAtMonthly = monthlyMicros * 12L
        if (yearlyAtMonthly > annualMicros) {
          (((yearlyAtMonthly - annualMicros) * 100.0) / yearlyAtMonthly).toInt().coerceIn(1, 95)
        } else null
      } else null

    val updated =
      defaultReferencePlans().map { ref ->
        val live = productDetailsById[ref.productId] ?: return@map ref
        if (ref.isSubscription) {
          val offer = selectSubscriptionOffer(live)
          val phases = offer?.pricingPhases?.pricingPhaseList.orEmpty()
          val recurringPhase = phases.lastOrNull()
          val introPhase = if (phases.size > 1) phases.firstOrNull() else null
          val price = recurringPhase?.formattedPrice ?: ref.displayPrice
          val periodWord =
            when (recurringPhase?.billingPeriod) {
              "P1Y" -> "year"
              "P1M" -> "month"
              "P1W" -> "week"
              else -> if (ref.productId == PaywallConfig.PRODUCT_PRO_ANNUAL) "year" else "month"
            }
          val introPrefix =
            if (introPhase != null && introPhase.priceAmountMicros == 0L) {
              "Includes free trial, then "
            } else ""
          val computedBadge =
            if (ref.productId == PaywallConfig.PRODUCT_PRO_ANNUAL && savingsPercent != null) {
              "BEST VALUE • SAVE $savingsPercent%"
            } else ref.badge
          ref.copy(
            badge = computedBadge,
            displayPrice = price,
            periodSummary = "${introPrefix}$price / $periodWord • billed via Google Play",
            autoRenewDisclosure =
              "Renews automatically every $periodWord at $price until canceled. Cancel anytime in Google Play > Subscriptions.",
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
      val allReturned = (foundSubs + foundInApp).filter { p ->
        p.products.any { it in PaywallConfig.ALL_PRO_SKUS }
      }
      val allPurchased =
        allReturned.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
      val hasPending =
        allReturned.any { it.purchaseState == Purchase.PurchaseState.PENDING }

      if (allPurchased.isNotEmpty()) {
        handlePurchases(allPurchased)
      } else if (hasPending) {
        _state.update {
          it.copy(
            statusMessage = "Your Google Play purchase is pending payment confirmation.",
            errorMessage = null,
          )
        }
      } else if (subsOk && inAppOk) {
        prefs.edit()
          .putBoolean(KEY_CACHED_IS_PRO, false)
          .remove(KEY_CACHED_PLAN_LABEL)
          .remove(KEY_CACHED_PRO_VERIFIED_AT)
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
      scope.launch {
        if (res.responseCode == BillingClient.BillingResponseCode.OK) {
          subsOk = true
          foundSubs = list
        }
        finalizeRestore()
      }
    }
    billingClient.queryPurchasesAsync(inAppParams) { res, list ->
      scope.launch {
        if (res.responseCode == BillingClient.BillingResponseCode.OK) {
          inAppOk = true
          foundInApp = list
        }
        finalizeRestore()
      }
    }
  }

  private fun acknowledgeWithRetry(purchase: Purchase, attempt: Int = 0) {
    val ackParams =
      AcknowledgePurchaseParams.newBuilder()
        .setPurchaseToken(purchase.purchaseToken)
        .build()
    billingClient.acknowledgePurchase(ackParams) { ackResult ->
      if (ackResult.responseCode == BillingClient.BillingResponseCode.OK) return@acknowledgePurchase
      Log.w(TAG, "Acknowledge attempt $attempt failed (${ackResult.responseCode}): ${ackResult.debugMessage}")
      val retryable =
        ackResult.responseCode in setOf(
          BillingClient.BillingResponseCode.SERVICE_DISCONNECTED,
          BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
          BillingClient.BillingResponseCode.NETWORK_ERROR,
          BillingClient.BillingResponseCode.ERROR,
        )
      if (retryable && attempt < 3) {
        scope.launch {
          delay(1500L * (1 shl attempt))
          acknowledgeWithRetry(purchase, attempt + 1)
        }
      }
    }
  }

  private fun handlePurchases(purchases: List<Purchase>) {
    val proPurchases = purchases.filter { p -> p.products.any { it in PaywallConfig.ALL_PRO_SKUS } }
    val validPurchased =
      proPurchases.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
    if (validPurchased.isEmpty()) {
      val hasPending = proPurchases.any { it.purchaseState == Purchase.PurchaseState.PENDING }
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
        acknowledgeWithRetry(purchase)
      }
    }

    val allSkus = validPurchased.flatMap { it.products }
    val planLabel =
      when {
        PaywallConfig.PRODUCT_PRO_LIFETIME in allSkus -> "All-Time Lifetime Unlock (Active)"
        PaywallConfig.PRODUCT_PRO_ANNUAL in allSkus -> "Pro Annual Subscription (Active)"
        PaywallConfig.PRODUCT_PRO_MONTHLY in allSkus -> "Pro Monthly Subscription (Active)"
        else -> return
      }

    prefs.edit()
      .putBoolean(KEY_CACHED_IS_PRO, true)
      .putString(KEY_CACHED_PLAN_LABEL, planLabel)
      .putLong(KEY_CACHED_PRO_VERIFIED_AT, System.currentTimeMillis())
      .apply()

    _state.update {
      it.copy(
        isPro = true,
        activePlanLabel = planLabel,
        statusMessage = "Angler Command Pro unlocked via Google Play.",
        errorMessage = null,
      )
    }
  }

  fun destroy() {
    scope.cancel()
    try {
      billingClient.endConnection()
    } catch (_: Exception) {
    }
  }

  companion object {
    @Volatile private var instance: BillingManager? = null

    fun getInstance(context: Context): BillingManager {
      return instance ?: synchronized(this) {
        instance ?: BillingManager(context.applicationContext).also { instance = it }
      }
    }
  }
}
