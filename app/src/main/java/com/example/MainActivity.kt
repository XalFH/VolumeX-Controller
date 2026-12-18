package com.example

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.VolumeUiEvent
import com.example.ui.VolumeViewModel
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.PresetsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.VolumeControllerTheme

private enum class AppTab(val testTag: String) {
    VOLUME("tab_volume"),
    PRESETS("tab_presets"),
    SETTINGS("tab_settings"),
}

class MainActivity : ComponentActivity() {

    private val viewModel: VolumeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            VolumeControllerTheme(themeMode = uiState.preferences.themeMode) {
                VolumeControllerApp(viewModel = viewModel)
            }
        }
    }
}

@Composable
private fun VolumeControllerApp(viewModel: VolumeViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var currentTab by remember { mutableStateOf(AppTab.VOLUME) }
    var showOverlayPermissionDialog by remember { mutableStateOf(false) }
    var showNotifPermissionDialog by remember { mutableStateOf(false) }
    var showDndPermissionDialog by remember { mutableStateOf(false) }
    var pendingEnableFloatingAfterNotif by remember { mutableStateOf(false) }

    // Refresh permissions & hardware volumes whenever user returns from Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val openDndSettings = {
        val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.emitMessage("Open Android Settings → Notifications → Do Not Disturb access.")
        }
    }

    val openOverlaySettings = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
        try {
            context.startActivity(intent)
        } catch (_: Exception) {
            viewModel.emitMessage("Open Android Settings → Apps → Special access → Display over other apps.")
        }
    }

    // Collect one-shot UI messages / snackbars
    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is VolumeUiEvent.Message -> {
                    val result = snackbarHostState.showSnackbar(
                        message = event.text,
                        actionLabel = if (event.suggestDndSettings) "Settings" else null,
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed && event.suggestDndSettings) {
                        showDndPermissionDialog = true
                    }
                }
            }
        }
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        viewModel.refreshSystemState()
        if (granted) {
            if (pendingEnableFloatingAfterNotif) {
                pendingEnableFloatingAfterNotif = false
                if (Settings.canDrawOverlays(context)) {
                    viewModel.setFloatingEnabled(true)
                } else {
                    showOverlayPermissionDialog = true
                }
            } else {
                viewModel.setNotificationEnabled(true)
            }
        } else {
            pendingEnableFloatingAfterNotif = false
            viewModel.emitMessage(context.getString(R.string.perm_notif_denied))
        }
    }

    val handleToggleFloating: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setFloatingEnabled(false)
        } else if (!Settings.canDrawOverlays(context)) {
            showOverlayPermissionDialog = true
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
            pendingEnableFloatingAfterNotif = true
            showNotifPermissionDialog = true
        } else {
            viewModel.setFloatingEnabled(true)
        }
    }

    val handleToggleNotification: (Boolean) -> Unit = { enable ->
        if (!enable) {
            viewModel.setNotificationEnabled(false)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !uiState.hasNotificationPermission) {
            pendingEnableFloatingAfterNotif = false
            showNotifPermissionDialog = true
        } else {
            viewModel.setNotificationEnabled(true)
        }
    }

    // Back button returns from secondary tabs to Volume Dashboard
    BackHandler(enabled = currentTab != AppTab.VOLUME) {
        currentTab = AppTab.VOLUME
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    androidx.compose.foundation.layout.Column {
                        androidx.compose.material3.HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline,
                            thickness = 1.dp,
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp,
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = { TabIcon(tab = tab) },
                                    label = { Text(tabLabel(tab), style = MaterialTheme.typography.labelMedium) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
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
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets(0, 0, 0, 0)),
                    ) {
                        AppTab.entries.forEach { tab ->
                            NavigationRailItem(
                                selected = currentTab == tab,
                                onClick = { currentTab = tab },
                                icon = { TabIcon(tab = tab) },
                                label = { Text(tabLabel(tab)) },
                                modifier = Modifier.testTag(tab.testTag),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(
                        targetState = currentTab,
                        animationSpec = tween(durationMillis = 180),
                        label = "tab_crossfade",
                    ) { tab ->
                        when (tab) {
                            AppTab.VOLUME -> DashboardScreen(
                                uiState = uiState,
                                onSetStreamPercent = viewModel::setStreamPercent,
                                onStepMedia = { viewModel.stepStream(com.example.data.VolumeStreamType.MEDIA, it) },
                                onToggleMute = viewModel::toggleMute,
                                onApplyPreset = viewModel::applyPreset,
                                onOpenSettings = { currentTab = AppTab.SETTINGS },
                                onOpenDndSettings = { showDndPermissionDialog = true },
                            )
                            AppTab.PRESETS -> PresetsScreen(
                                uiState = uiState,
                                currentPercentages = viewModel::currentStreamPercentages,
                                onApplyPreset = viewModel::applyPreset,
                                onSavePreset = viewModel::savePreset,
                                onDeletePreset = viewModel::deletePreset,
                            )
                            AppTab.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onToggleFloating = handleToggleFloating,
                                onToggleNotification = handleToggleNotification,
                                onFloatingSizeChange = viewModel::setFloatingSizeDp,
                                onFloatingOpacityChange = viewModel::setFloatingOpacity,
                                onThemeModeChange = viewModel::setThemeMode,
                                onToggleVibration = viewModel::setVibrationEnabled,
                                onOpenDndSettings = { showDndPermissionDialog = true },
                                onResetSettings = viewModel::resetAllSettings,
                                onMessage = viewModel::emitMessage,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showOverlayPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showOverlayPermissionDialog = false
                viewModel.emitMessage(context.getString(R.string.perm_overlay_denied))
            },
            title = { Text(stringResource(R.string.perm_overlay_title)) },
            text = { Text(stringResource(R.string.perm_overlay_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showOverlayPermissionDialog = false
                        // Optimistically mark intent to enable once granted on resume
                        viewModel.setFloatingEnabled(true)
                        openOverlaySettings()
                    },
                    modifier = Modifier.testTag("dialog_overlay_grant"),
                ) {
                    Text(stringResource(R.string.perm_overlay_action))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showOverlayPermissionDialog = false
                    viewModel.emitMessage(context.getString(R.string.perm_overlay_denied))
                }) {
                    Text("Not Now")
                }
            },
        )
    }

    if (showNotifPermissionDialog) {
        AlertDialog(
            onDismissRequest = {
                showNotifPermissionDialog = false
                pendingEnableFloatingAfterNotif = false
            },
            title = { Text(stringResource(R.string.perm_notif_title)) },
            text = { Text(stringResource(R.string.perm_notif_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showNotifPermissionDialog = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.setNotificationEnabled(true)
                        }
                    },
                    modifier = Modifier.testTag("dialog_notif_grant"),
                ) {
                    Text("Allow")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showNotifPermissionDialog = false
                    pendingEnableFloatingAfterNotif = false
                    viewModel.emitMessage(context.getString(R.string.perm_notif_denied))
                }) {
                    Text("Not Now")
                }
            },
        )
    }

    if (showDndPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showDndPermissionDialog = false },
            title = { Text(stringResource(R.string.perm_dnd_title)) },
            text = { Text(stringResource(R.string.perm_dnd_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDndPermissionDialog = false
                        openDndSettings()
                    },
                    modifier = Modifier.testTag("dialog_dnd_grant"),
                ) {
                    Text(stringResource(R.string.perm_overlay_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDndPermissionDialog = false }) {
                    Text("Skip")
                }
            },
        )
    }
}

@Composable
private fun TabIcon(tab: AppTab) {
    when (tab) {
        AppTab.VOLUME -> Icon(
            painter = painterResource(R.drawable.ic_tile_volume),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        AppTab.PRESETS -> Icon(
            painter = painterResource(R.drawable.ic_sliders),
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
        AppTab.SETTINGS -> Icon(
            imageVector = Icons.Outlined.Settings,
            contentDescription = null,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun tabLabel(tab: AppTab): String = when (tab) {
    AppTab.VOLUME -> stringResource(R.string.nav_volume)
    AppTab.PRESETS -> stringResource(R.string.nav_presets)
    AppTab.SETTINGS -> stringResource(R.string.nav_settings)
}
