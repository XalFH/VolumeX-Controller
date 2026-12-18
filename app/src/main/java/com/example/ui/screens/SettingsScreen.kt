package com.example.ui.screens

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon as AndroidIcon
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.BuildConfig
import com.example.R
import com.example.data.ThemeMode
import com.example.service.VolumeQuickTileService
import com.example.ui.VolumeUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: VolumeUiState,
    onToggleFloating: (Boolean) -> Unit,
    onToggleNotification: (Boolean) -> Unit,
    onFloatingSizeChange: (Int) -> Unit,
    onFloatingOpacityChange: (Float) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleVibration: (Boolean) -> Unit,
    onOpenDndSettings: () -> Unit,
    onResetSettings: () -> Unit,
    onMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showQsInstructions by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showPrivacyDialog by remember { mutableStateOf(false) }

    val prefs = uiState.preferences
    val accent = MaterialTheme.colorScheme.primary

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.fillMaxSize(),
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }

        // Section: Quick Controls
        item {
            SettingsSectionHeader(stringResource(R.string.settings_section_controls))
            SettingsGroupCard {
                SettingsSwitchRow(
                    iconRes = R.drawable.ic_bubble,
                    title = stringResource(R.string.settings_floating_title),
                    subtitle = if (uiState.hasOverlayPermission) {
                        stringResource(R.string.settings_floating_desc)
                    } else {
                        "Tap to allow “Display over other apps”"
                    },
                    checked = prefs.floatingEnabled && uiState.hasOverlayPermission,
                    onCheckedChange = onToggleFloating,
                    testTag = "switch_floating_controller",
                )

                DividerInset()

                // Floating Button Size + Opacity with matching light minimal preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_floating_size),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${prefs.floatingSizeDp} dp",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accent,
                                )
                            }
                            Slider(
                                value = prefs.floatingSizeDp.toFloat(),
                                onValueChange = { onFloatingSizeChange(it.roundToInt()) },
                                valueRange = 48f..72f,
                                steps = 5,
                                modifier = Modifier.testTag("slider_floating_size"),
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.settings_floating_opacity),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${(prefs.floatingOpacity * 100).roundToInt()}%",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = accent,
                                )
                            }
                            Slider(
                                value = prefs.floatingOpacity,
                                onValueChange = onFloatingOpacityChange,
                                valueRange = 0.35f..1.0f,
                                modifier = Modifier.testTag("slider_floating_opacity"),
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        // Light minimal floating button preview
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.size(76.dp),
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                border = BorderStroke(1.5.dp, Color(0xFFCBD5E1)),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .size(prefs.floatingSizeDp.dp)
                                    .alpha(prefs.floatingOpacity),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_tile_volume),
                                        contentDescription = null,
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size((prefs.floatingSizeDp * 0.42f).dp),
                                    )
                                }
                            }
                        }
                    }
                }

                DividerInset()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleNotification(!prefs.notificationEnabled) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    IconBadge(bgColor = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_notif_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (uiState.hasNotificationPermission) {
                                stringResource(R.string.settings_notif_desc)
                            } else {
                                "Requires notification permission on Android 13+"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = prefs.notificationEnabled && uiState.hasNotificationPermission,
                        onCheckedChange = onToggleNotification,
                        modifier = Modifier.testTag("switch_persistent_notification"),
                    )
                }

                DividerInset()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBadge(bgColor = MaterialTheme.colorScheme.primaryContainer) {
                            Icon(
                                painter = painterResource(R.drawable.ic_tile_add),
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_qs_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_qs_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            Button(
                                onClick = {
                                    val sbm = context.getSystemService(StatusBarManager::class.java)
                                    val component = ComponentName(context, VolumeQuickTileService::class.java)
                                    val icon = AndroidIcon.createWithResource(context, R.drawable.ic_tile_volume)
                                    sbm?.requestAddTileService(
                                        component,
                                        context.getString(R.string.qs_tile_label),
                                        icon,
                                        ContextCompat.getMainExecutor(context),
                                    ) { result ->
                                        when (result) {
                                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                                onMessage("Quick Settings tile added!")
                                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                                onMessage("Tile is already in Quick Settings")
                                            else -> showQsInstructions = true
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("add_qs_tile_button"),
                            ) {
                                Text(stringResource(R.string.settings_qs_add_btn), style = MaterialTheme.typography.labelLarge)
                            }
                        }
                        FilledTonalButton(
                            onClick = { showQsInstructions = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("qs_tile_help_button"),
                        ) {
                            Text("Guide", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }

                DividerInset()

                SettingsActionRow(
                    iconRes = R.drawable.ic_shield,
                    tint = if (uiState.hasDndAccess) Color(0xFF059669) else MaterialTheme.colorScheme.onSurfaceVariant,
                    bgColor = if (uiState.hasDndAccess) Color(0xFFECFDF5) else MaterialTheme.colorScheme.surfaceVariant,
                    title = stringResource(R.string.settings_dnd_title),
                    subtitle = if (uiState.hasDndAccess) {
                        stringResource(R.string.settings_dnd_granted)
                    } else {
                        stringResource(R.string.settings_dnd_denied)
                    },
                    onClick = onOpenDndSettings,
                    testTag = "row_dnd_access",
                )
            }
        }

        // Section: Appearance & Feedback
        item {
            SettingsSectionHeader(stringResource(R.string.settings_section_appearance))
            SettingsGroupCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.settings_theme_title),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ThemeOptionChip(
                            label = stringResource(R.string.theme_light),
                            iconRes = R.drawable.ic_sun,
                            selected = prefs.themeMode == ThemeMode.LIGHT,
                            onClick = { onThemeModeChange(ThemeMode.LIGHT) },
                            testTag = "theme_chip_light",
                            modifier = Modifier.weight(1f),
                        )
                        ThemeOptionChip(
                            label = stringResource(R.string.theme_dark),
                            iconRes = R.drawable.ic_moon,
                            selected = prefs.themeMode == ThemeMode.DARK,
                            onClick = { onThemeModeChange(ThemeMode.DARK) },
                            testTag = "theme_chip_dark",
                            modifier = Modifier.weight(1f),
                        )
                        ThemeOptionChip(
                            label = stringResource(R.string.theme_system),
                            iconRes = R.drawable.ic_stream_system,
                            selected = prefs.themeMode == ThemeMode.SYSTEM,
                            onClick = { onThemeModeChange(ThemeMode.SYSTEM) },
                            testTag = "theme_chip_system",
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                DividerInset()

                SettingsSwitchRow(
                    iconRes = R.drawable.ic_vibrate,
                    title = stringResource(R.string.settings_vibration_title),
                    subtitle = stringResource(R.string.settings_vibration_desc),
                    checked = prefs.vibrationEnabled,
                    onCheckedChange = onToggleVibration,
                    testTag = "switch_vibration",
                )
            }
        }

        // Section: Application
        item {
            SettingsSectionHeader(stringResource(R.string.settings_section_app))
            SettingsGroupCard {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showResetConfirm = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("row_reset_settings"),
                ) {
                    IconBadge(bgColor = MaterialTheme.colorScheme.errorContainer) {
                        Icon(
                            imageVector = Icons.Outlined.Refresh,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_reset_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.settings_reset_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                DividerInset()

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAboutDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                        .testTag("row_about_app"),
                ) {
                    IconBadge(bgColor = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = accent,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_about_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                R.string.settings_about_desc,
                                BuildConfig.VERSION_NAME,
                                BuildConfig.APPLICATION_ID,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                DividerInset()

                SettingsActionRow(
                    iconRes = R.drawable.ic_shield,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    bgColor = MaterialTheme.colorScheme.surfaceVariant,
                    title = stringResource(R.string.settings_privacy_title),
                    subtitle = stringResource(R.string.settings_privacy_desc),
                    onClick = { showPrivacyDialog = true },
                    testTag = "row_privacy_policy",
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    if (showQsInstructions) {
        AlertDialog(
            onDismissRequest = { showQsInstructions = false },
            title = { Text(stringResource(R.string.settings_qs_instructions_title)) },
            text = { Text(stringResource(R.string.settings_qs_instructions)) },
            confirmButton = {
                TextButton(onClick = { showQsInstructions = false }) { Text("Got it") }
            },
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text(stringResource(R.string.settings_reset_title)) },
            text = { Text(stringResource(R.string.settings_reset_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onResetSettings()
                        showResetConfirm = false
                    },
                    modifier = Modifier.testTag("confirm_reset_button"),
                ) {
                    Text("Reset", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.settings_about_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.about_body,
                        BuildConfig.APPLICATION_ID,
                        BuildConfig.VERSION_NAME,
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Close") }
            },
        )
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text(stringResource(R.string.settings_privacy_title)) },
            text = { Text(stringResource(R.string.privacy_body)) },
            confirmButton = {
                TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") }
            },
        )
    }
}

@Composable
private fun SettingsSectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp)
            .padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 720.dp),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun DividerInset() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun IconBadge(bgColor: Color, content: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bgColor),
    ) {
        content()
    }
}

@Composable
private fun SettingsSwitchRow(
    iconRes: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        IconBadge(bgColor = MaterialTheme.colorScheme.primaryContainer) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
private fun SettingsActionRow(
    iconRes: Int,
    tint: Color,
    bgColor: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag(testTag),
    ) {
        IconBadge(bgColor = bgColor) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ThemeOptionChip(
    label: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ),
        onClick = onClick,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
            )
        }
    }
}
