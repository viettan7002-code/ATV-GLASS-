package com.example.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Gamepad
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.TvConnectionState
import com.example.ui.components.ConnectionStatusPill
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.screens.AppsAndApkScreen
import com.example.ui.screens.ConnectScreen
import com.example.ui.screens.RemoteScreen
import com.example.ui.screens.ShellScreen
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import androidx.compose.foundation.clickable
import com.example.ui.viewmodel.TvRemoteViewModel
import kotlinx.serialization.Serializable

@Serializable data object ConnectRoute

@Serializable data object RemoteRoute

@Serializable data object AppsRoute

@Serializable data object ShellRoute

private data class NavTabItem(
  val route: Any,
  val label: String,
  val icon: ImageVector,
  val testTag: String,
)

private val TopLevelTabs =
  listOf(
    NavTabItem(ConnectRoute, "Kết nối", Icons.Rounded.Router, "nav_connect"),
    NavTabItem(RemoteRoute, "Remote", Icons.Rounded.Gamepad, "nav_remote"),
    NavTabItem(AppsRoute, "Ứng dụng", Icons.Rounded.Apps, "nav_apps"),
    NavTabItem(ShellRoute, "Shell", Icons.Rounded.Terminal, "nav_shell"),
  )

@Composable
fun TvRemoteApp(
  isWideScreen: Boolean,
  viewModel: TvRemoteViewModel = viewModel(),
) {
  val navController = rememberNavController()
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentDestination = backStackEntry?.destination
  val snackbarHostState = remember { SnackbarHostState() }

  val connectionState by viewModel.connectionState.collectAsStateWithLifecycle()
  val savedDevices by viewModel.savedDevices.collectAsStateWithLifecycle()
  val discoveredDevices by viewModel.discoveredDevices.collectAsStateWithLifecycle()
  val isScanningLan by viewModel.isScanningLan.collectAsStateWithLifecycle()
  val localSubnetHint by viewModel.localSubnetHint.collectAsStateWithLifecycle()
  val lastIp by viewModel.lastIp.collectAsStateWithLifecycle()
  val lastPort by viewModel.lastPort.collectAsStateWithLifecycle()

  val tvScreenBitmap by viewModel.tvScreenBitmap.collectAsStateWithLifecycle()
  val isMirroringLive by viewModel.isMirroringLive.collectAsStateWithLifecycle()
  val liveMirrorMode by viewModel.liveMirrorMode.collectAsStateWithLifecycle()
  val hasRenderedVideoFrame by viewModel.hasRenderedVideoFrame.collectAsStateWithLifecycle()
  val videoAspectRatio by viewModel.videoAspectRatio.collectAsStateWithLifecycle()
  val isCapturingFrame by viewModel.isCapturingFrame.collectAsStateWithLifecycle()
  val mirrorError by viewModel.mirrorError.collectAsStateWithLifecycle()

  val filteredApps by viewModel.filteredApps.collectAsStateWithLifecycle()
  val appFilterMode by viewModel.appFilterMode.collectAsStateWithLifecycle()
  val isLoadingApps by viewModel.isLoadingApps.collectAsStateWithLifecycle()
  val busyPackage by viewModel.busyPackage.collectAsStateWithLifecycle()
  val apkInstallState by viewModel.apkInstallState.collectAsStateWithLifecycle()

  val fileTransferState by viewModel.fileTransferState.collectAsStateWithLifecycle()
  val remoteDir by viewModel.remoteDir.collectAsStateWithLifecycle()
  val remoteFiles by viewModel.remoteFiles.collectAsStateWithLifecycle()
  val isLoadingRemoteFiles by viewModel.isLoadingRemoteFiles.collectAsStateWithLifecycle()

  val shellEntries by viewModel.shellEntries.collectAsStateWithLifecycle()
  val isRunningShell by viewModel.isRunningShell.collectAsStateWithLifecycle()

  LaunchedEffect(Unit) {
    viewModel.toastMessages.collect { message ->
      snackbarHostState.currentSnackbarData?.dismiss()
      snackbarHostState.showSnackbar(message)
    }
  }

  fun navigateToTab(route: Any) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  val statusLabel =
    when (val state = connectionState) {
      is TvConnectionState.Connected -> "${state.device.model} (${state.device.ip})"
      is TvConnectionState.Connecting -> "Đang kết nối ${state.ip}..."
      is TvConnectionState.Error -> "Lỗi kết nối"
      TvConnectionState.Disconnected -> "Chưa kết nối TV"
    }

  LiquidGlassBackground {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      snackbarHost = {
        SnackbarHost(
          hostState = snackbarHostState,
          modifier = Modifier.padding(bottom = if (isWideScreen) 16.dp else 4.dp),
        ) { data ->
          Snackbar(
            snackbarData = data,
            containerColor = Color(0xFF101D3D),
            contentColor = TextPrimary,
            shape = RoundedCornerShape(18.dp),
          )
        }
      },
      bottomBar = {
        if (!isWideScreen) {
          Surface(
            color = GlassFillDark.copy(alpha = 0.86f),
            border = BorderStroke(1.dp, GlassBorderLight),
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            NavigationBar(
              containerColor = Color.Transparent,
              tonalElevation = 0.dp,
              modifier = Modifier.navigationBarsPadding(),
            ) {
              TopLevelTabs.forEach { tab ->
                val selected = currentDestination?.hasRoute(tab.route::class) == true
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                  label = {
                    Text(
                      text = tab.label,
                      style = MaterialTheme.typography.labelMedium,
                      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    )
                  },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = AccentCyan,
                      selectedTextColor = AccentCyan,
                      indicatorColor = GlassFillElevated,
                      unselectedIconColor = TextMuted,
                      unselectedTextColor = TextSecondary,
                    ),
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(innerPadding),
      ) {
        if (isWideScreen) {
          Surface(
            color = GlassFillDark.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, GlassBorderLight),
            modifier = Modifier.fillMaxHeight(),
          ) {
            NavigationRail(
              containerColor = Color.Transparent,
              modifier = Modifier.statusBarsPadding().navigationBarsPadding(),
            ) {
              TopLevelTabs.forEach { tab ->
                val selected = currentDestination?.hasRoute(tab.route::class) == true
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = { Icon(imageVector = tab.icon, contentDescription = tab.label) },
                  label = { Text(tab.label) },
                  colors =
                    NavigationRailItemDefaults.colors(
                      selectedIconColor = AccentCyan,
                      selectedTextColor = AccentCyan,
                      indicatorColor = GlassFillElevated,
                      unselectedIconColor = TextMuted,
                      unselectedTextColor = TextSecondary,
                    ),
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }
          }
        }

        Column(modifier = Modifier.weight(1f).fillMaxSize()) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            val brandShape = RoundedCornerShape(16.dp)
            val statusDotColor =
              when (connectionState) {
                is TvConnectionState.Connected -> StatusConnected
                is TvConnectionState.Connecting -> StatusWarning
                is TvConnectionState.Error,
                TvConnectionState.Disconnected -> StatusError
              }
            Box(
              modifier =
                Modifier
                  .shadow(8.dp, brandShape, ambientColor = Color.Black.copy(alpha = 0.45f))
                  .clip(brandShape)
                  .background(
                    Brush.linearGradient(
                      colors = listOf(GlassFillElevated, GlassFillDark.copy(alpha = 0.72f))
                    )
                  )
                  .border(
                    width = 1.dp,
                    brush =
                      Brush.linearGradient(
                        colors = listOf(AccentCyan.copy(alpha = 0.75f), GlassBorderLight)
                      ),
                    shape = brandShape,
                  )
                  .clickable { navigateToTab(ConnectRoute) }
                  .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Tv,
                  contentDescription = null,
                  tint = AccentCyan,
                )
                Text(
                  text = "ATV Glass",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = TextPrimary,
                )
                Box(
                  modifier =
                    Modifier
                      .size(14.dp)
                      .clip(CircleShape)
                      .background(statusDotColor.copy(alpha = 0.25f)),
                  contentAlignment = Alignment.Center,
                ) {
                  Box(
                    modifier =
                      Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(statusDotColor),
                  )
                }
              }
            }
            if (connectionState !is TvConnectionState.Disconnected) {
              ConnectionStatusPill(
                isConnected = connectionState is TvConnectionState.Connected,
                isBusy = connectionState is TvConnectionState.Connecting,
                statusLabel = statusLabel,
                onClick = { navigateToTab(ConnectRoute) },
              )
            }
          }

          Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            NavHost(
              navController = navController,
              startDestination = ConnectRoute,
            ) {
              composable<ConnectRoute> {
                ConnectScreen(
                  connectionState = connectionState,
                  savedDevices = savedDevices,
                  discoveredDevices = discoveredDevices,
                  isScanningLan = isScanningLan,
                  localSubnetHint = localSubnetHint,
                  lastIp = lastIp,
                  lastPort = lastPort,
                  onConnect = viewModel::connectToTv,
                  onDisconnect = viewModel::disconnectTv,
                  onScanLan = viewModel::scanLanDevices,
                  onRemoveSaved = viewModel::removeSavedDevice,
                )
              }
              composable<RemoteRoute> {
                RemoteScreen(
                  connectionState = connectionState,
                  tvScreenBitmap = tvScreenBitmap,
                  isMirroringLive = isMirroringLive,
                  liveMirrorMode = liveMirrorMode,
                  hasRenderedVideoFrame = hasRenderedVideoFrame,
                  videoAspectRatio = videoAspectRatio,
                  isCapturingFrame = isCapturingFrame,
                  mirrorError = mirrorError,
                  openKeyboardEvents = viewModel.openKeyboardEvents,
                  onToggleLiveMirroring = viewModel::toggleLiveMirroring,
                  onStopMirroring = viewModel::stopLiveMirroring,
                  onCaptureSingleFrame = viewModel::captureSingleFrame,
                  onSendScreenTap = viewModel::sendScreenTap,
                  onAttachMirrorSurface = viewModel::attachMirrorSurface,
                  onDetachMirrorSurface = viewModel::detachMirrorSurface,
                  onSendKey = viewModel::sendRemoteKey,
                  onClearBackgroundApps = viewModel::clearBackgroundApps,
                  onSendText = viewModel::sendTextInput,
                  onGoToConnect = { navigateToTab(ConnectRoute) },
                )
              }
              composable<AppsRoute> {
                AppsAndApkScreen(
                  connectionState = connectionState,
                  apps = filteredApps,
                  filterMode = appFilterMode,
                  isLoadingApps = isLoadingApps,
                  busyPackage = busyPackage,
                  apkInstallState = apkInstallState,
                  fileTransferState = fileTransferState,
                  remoteDir = remoteDir,
                  remoteFiles = remoteFiles,
                  isLoadingRemoteFiles = isLoadingRemoteFiles,
                  onFilterChange = viewModel::updateAppFilter,
                  onRefreshApps = viewModel::loadInstalledApps,
                  onPickApkUri = viewModel::installApkFromUri,
                  onResetApkState = viewModel::resetApkState,
                  onTrimAllCaches = viewModel::trimAllTvCaches,
                  onChangeRemoteDir = viewModel::changeRemoteDir,
                  onRefreshRemoteFiles = { viewModel.loadRemoteFiles() },
                  onPushFileUri = viewModel::pushFileToTv,
                  onPullRemoteFile = viewModel::pullFileFromTv,
                  onResetFileTransferState = viewModel::resetFileTransferState,
                  onLaunchApp = viewModel::launchApp,
                  onToggleFreeze = viewModel::toggleAppFreeze,
                  onClearAppCache = viewModel::clearAppCacheAndData,
                  onUninstallApp = viewModel::uninstallApp,
                  onGoToConnect = { navigateToTab(ConnectRoute) },
                )
              }
              composable<ShellRoute> {
                ShellScreen(
                  connectionState = connectionState,
                  entries = shellEntries,
                  isRunning = isRunningShell,
                  onRunCommand = viewModel::runShellCommand,
                  onClearHistory = viewModel::clearShellHistory,
                  onGoToConnect = { navigateToTab(ConnectRoute) },
                )
              }
            }
          }
        }
      }
    }
  }
}
