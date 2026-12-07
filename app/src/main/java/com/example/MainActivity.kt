package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.core.content.ContextCompat
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Phishing
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Phishing
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.CastlineDatabase
import com.example.data.remote.configureAppCheck
import com.example.data.remote.configureCrashlytics
import com.example.data.remote.setCrashlyticsScreenBreadcrumb
import com.example.data.repository.LOCAL_GUEST_UID
import com.example.ui.AnglerViewModel
import com.example.ui.CatchDraftPreFill
import com.example.ui.auth.authStateFlow
import com.example.ui.auth.signOutUser
import com.example.ui.screens.CatchLogScreen
import com.example.ui.screens.CommunityScreen
import com.example.ui.screens.FishIdScreen
import com.example.ui.screens.LogCatchDialog
import com.example.ui.screens.ProPaywallSheet
import com.example.ui.screens.StructureMapScreen
import com.example.ui.screens.TackleAndGuidesScreen
import com.example.ui.screens.ZeroKnowledgeLockOverlay
import com.example.ui.theme.CastlineTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private sealed class AnglerTab(
  val route: String,
  val label: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String,
) {
  data object Map :
    AnglerTab("map", "Map", Icons.Rounded.Map, Icons.Outlined.Map, "nav_map")

  data object Catches :
    AnglerTab("catches", "Catches", Icons.Rounded.Phishing, Icons.Outlined.Phishing, "nav_catches")

  data object Community :
    AnglerTab("community", "Club", Icons.Rounded.People, Icons.Outlined.People, "nav_community")

  data object FishId :
    AnglerTab("fish_id", "Fish ID", Icons.Rounded.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_fish_id")

  data object Tackle :
    AnglerTab("tackle", "Tackle", Icons.Rounded.Inventory2, Icons.Outlined.Inventory2, "nav_tackle")
}

class MainActivity : ComponentActivity() {
  private var pendingCameraPermissionCallback: ((Boolean) -> Unit)? = null
  private var pendingLocationPermissionCallback: ((Boolean) -> Unit)? = null

  private val catchLoggingPermissionsLauncher =
    registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
      val cameraGranted =
        results[Manifest.permission.CAMERA] == true ||
          ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
      val locationGranted =
        results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
          results[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
          ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED ||
          ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
      pendingCameraPermissionCallback?.invoke(cameraGranted)
      pendingCameraPermissionCallback = null
      pendingLocationPermissionCallback?.invoke(locationGranted)
      pendingLocationPermissionCallback = null
    }

  fun requestCatchLoggingPermissions(
    onCameraResult: ((Boolean) -> Unit)? = null,
    onLocationResult: ((Boolean) -> Unit)? = null,
  ) {
    val requiredPermissions =
      arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
      )
    val locationAlreadyGranted =
      ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
          PackageManager.PERMISSION_GRANTED
    val missingPermissions =
      requiredPermissions.filter { perm ->
        ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED
      }
    if (missingPermissions.isEmpty()) {
      onCameraResult?.invoke(true)
      onLocationResult?.invoke(true)
    } else {
      if (locationAlreadyGranted) {
        onLocationResult?.invoke(true)
      } else {
        pendingLocationPermissionCallback = onLocationResult
      }
      pendingCameraPermissionCallback = onCameraResult
      catchLoggingPermissionsLauncher.launch(missingPermissions.toTypedArray())
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    configureAppCheck(this, intent)
    configureCrashlytics(this)
    enableEdgeToEdge()

    lifecycleScope.launch {
      CastlineDatabase.ensureSeeded(CastlineDatabase.getInstance(applicationContext))
    }

    setContent {
      val incomingTripUri =
        remember(intent?.dataString) {
          val uri = intent?.data?.takeIf { (it.scheme == "anglercommand" || it.scheme == "angleriq") && it.host == "trip" }?.toString()
          if (uri != null) intent?.data = null
          uri
        }
      CastlineTheme {
        AppNavigation(
          incomingTripLink = incomingTripUri,
          onRequestCatchCameraPermission = { onResult ->
            requestCatchLoggingPermissions(onCameraResult = onResult)
          },
          onEnsureLaunchPermissions = { onLocationResult ->
            requestCatchLoggingPermissions(onLocationResult = onLocationResult)
          },
        )
      }
    }
  }
}

@Composable
private fun AppNavigation(
  incomingTripLink: String? = null,
  onRequestCatchCameraPermission: ((Boolean) -> Unit) -> Unit,
  onEnsureLaunchPermissions: ((Boolean) -> Unit) -> Unit,
) {
  val currentUser by
    remember { Firebase.auth.authStateFlow() }
      .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

  val user = currentUser
  val activeUid = user?.uid ?: LOCAL_GUEST_UID
  val displayName =
    if (user != null) {
      user.displayName?.takeIf { it.isNotBlank() }
        ?: user.email?.substringBefore("@")
        ?: "Angler"
    } else {
      "Local Vault"
    }

  key(activeUid) {
    val viewModel: AnglerViewModel =
      viewModel(
        key = activeUid,
        factory = AnglerViewModel.provideFactory(currentUserId = activeUid, currentUserName = displayName),
      )
    AnglerMainScaffold(
      viewModel = viewModel,
      incomingTripLink = incomingTripLink,
      onRequestCatchCameraPermission = onRequestCatchCameraPermission,
      onEnsureLaunchPermissions = onEnsureLaunchPermissions,
    )
  }
}

@Composable
private fun AnglerMainScaffold(
  viewModel: AnglerViewModel,
  incomingTripLink: String? = null,
  onRequestCatchCameraPermission: ((Boolean) -> Unit) -> Unit,
  onEnsureLaunchPermissions: ((Boolean) -> Unit) -> Unit,
) {
  val context = LocalContext.current
  val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
  val scope = rememberCoroutineScope()
  val credentialManager = remember(context) { CredentialManager.create(context) }

  DisposableEffect(lifecycleOwner, viewModel) {
    val observer =
      androidx.lifecycle.LifecycleEventObserver { _, event ->
        if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
          viewModel.refreshBillingOnResume()
          viewModel.retryAutoDetectIfNeeded(context)
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(incomingTripLink) {
    if (!incomingTripLink.isNullOrBlank()) {
      viewModel.importDesktopTripPlan(context, incomingTripLink)
    }
  }

  LaunchedEffect(viewModel.currentUserId) {
    onEnsureLaunchPermissions { locationGranted ->
      if (locationGranted) {
        viewModel.autoDetectUserLocationOnLaunch(context)
      }
    }
  }

  val navController = rememberNavController()
  val snackbarHostState = remember { SnackbarHostState() }
  val actionError by viewModel.actionError.collectAsStateWithLifecycle()
  val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
  val catchDraftPreFill by viewModel.catchDraftPreFill.collectAsStateWithLifecycle()
  val billingState by viewModel.billingState.collectAsStateWithLifecycle()
  val isPaywallOpen by viewModel.isPaywallOpen.collectAsStateWithLifecycle()
  val paywallFeature by viewModel.paywallFeature.collectAsStateWithLifecycle()
  val vaultLockState by viewModel.vaultLockState.collectAsStateWithLifecycle()

  var isLogCatchOpen by remember { mutableStateOf(false) }

  LaunchedEffect(actionError, statusBanner) {
    val msg = actionError ?: statusBanner
    if (!msg.isNullOrBlank()) {
      snackbarHostState.showSnackbar(msg)
      viewModel.clearMessages()
    }
  }

  val tabs = remember {
    listOf(
      AnglerTab.Map,
      AnglerTab.Catches,
      AnglerTab.FishId,
      AnglerTab.Tackle,
      AnglerTab.Community,
    )
  }

  Scaffold(
    contentWindowInsets = WindowInsets(0, 0, 0, 0),
    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
    bottomBar = {
      Column {
        HorizontalDivider(
          thickness = 0.5.dp,
          color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        )
        NavigationBar(
          containerColor = MaterialTheme.colorScheme.surface,
          tonalElevation = 0.dp,
        ) {
          val navBackStackEntry by navController.currentBackStackEntryAsState()
          val currentDestination = navBackStackEntry?.destination
          tabs.forEach { tab ->
            val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
            NavigationBarItem(
              selected = selected,
              onClick = {
                setCrashlyticsScreenBreadcrumb(tab.route)
                navController.navigate(tab.route) {
                  popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                  launchSingleTop = true
                  restoreState = true
                }
              },
              icon = {
                Icon(
                  imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                  contentDescription = tab.label,
                )
              },
              label = {
                Text(
                  text = tab.label,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              },
              colors =
                NavigationBarItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
              modifier = Modifier.testTag(tab.testTag),
            )
          }
        }
      }
    },
  ) { innerPadding ->
    NavHost(
      navController = navController,
      startDestination = AnglerTab.Map.route,
      modifier = Modifier.padding(innerPadding),
    ) {
      composable(AnglerTab.Map.route) {
        StructureMapScreen(
          viewModel = viewModel,
          onNavigateToLogCatch = { preFill ->
            viewModel.setCatchPreFill(preFill)
            isLogCatchOpen = true
          },
        )
      }
      composable(AnglerTab.Catches.route) {
        CatchLogScreen(
          viewModel = viewModel,
          onOpenLogCatch = {
            viewModel.setCatchPreFill(null)
            isLogCatchOpen = true
          },
        )
      }
      composable(AnglerTab.Community.route) {
        CommunityScreen(
          viewModel = viewModel,
          onOpenLogCatch = {
            viewModel.setCatchPreFill(null)
            isLogCatchOpen = true
          },
          onSignOut = {
            signOutUser(context = context, credentialManager = credentialManager, scope = scope)
          },
        )
      }
      composable(AnglerTab.FishId.route) {
        FishIdScreen(
          viewModel = viewModel,
          onNavigateToMap = {
            navController.navigate(AnglerTab.Map.route) {
              popUpTo(navController.graph.findStartDestination().id) { saveState = true }
              launchSingleTop = true
              restoreState = true
            }
          },
          onNavigateToLogCatch = { preFill ->
            viewModel.setCatchPreFill(preFill)
            isLogCatchOpen = true
          },
        )
      }
      composable(AnglerTab.Tackle.route) {
        TackleAndGuidesScreen(viewModel = viewModel)
      }
    }
  }

  if (isLogCatchOpen) {
    LogCatchDialog(
      viewModel = viewModel,
      preFill = catchDraftPreFill,
      onRequestCameraPermission = onRequestCatchCameraPermission,
      onDismiss = {
        isLogCatchOpen = false
        viewModel.setCatchPreFill(null)
      },
    )
  }

  if (isPaywallOpen) {
    ProPaywallSheet(
      billingState = billingState,
      triggeredFeature = paywallFeature,
      onPurchasePlan = { activity, plan -> viewModel.purchasePlan(activity, plan) },
      onRestorePurchases = viewModel::restorePurchases,
      onTogglePaywallGate = viewModel::setPaywallEnabled,
      onDismiss = viewModel::dismissProPaywall,
    )
  }

  if (vaultLockState.isLocked) {
    ZeroKnowledgeLockOverlay(
      lockState = vaultLockState,
      onVerifyPin = viewModel::verifyVaultPinAndUnlock,
      onDeviceCredentialSuccess = viewModel::unlockVaultViaDeviceCredential,
      onClearError = viewModel::clearVaultLockError,
    )
  }
}
