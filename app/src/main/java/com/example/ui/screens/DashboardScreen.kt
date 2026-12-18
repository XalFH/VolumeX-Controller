package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.StreamState
import com.example.data.VolumePreset
import com.example.data.VolumeStreamType
import com.example.ui.VolumeUiState
import com.example.ui.components.StreamChannelCard
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    uiState: VolumeUiState,
    onSetStreamPercent: (VolumeStreamType, Int) -> Unit,
    onStepMedia: (Int) -> Unit,
    onToggleMute: (VolumeStreamType) -> Unit,
    onApplyPreset: (VolumePreset) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenDndSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mediaState = uiState.streams[VolumeStreamType.MEDIA] ?: StreamState(
        type = VolumeStreamType.MEDIA,
        current = 0,
        min = 0,
        max = 15,
        isMuted = true,
    )
    val mediaMuted = mediaState.isMuted || (mediaState.canReachZero && mediaState.current == 0)
    val otherStreams = VolumeStreamType.entries.filter { it != VolumeStreamType.MEDIA }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWide = maxWidth >= 700.dp

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            // Minimal Header
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .padding(bottom = 4.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_art),
                        contentDescription = stringResource(R.string.cd_app_logo),
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = stringResource(R.string.app_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("header_settings_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = stringResource(R.string.cd_open_settings),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Primary Media Volume Horizontal Slider Card
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .testTag("stream_card_media"),
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (mediaMuted) {
                                            MaterialTheme.colorScheme.surfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.primaryContainer
                                        }
                                    )
                                    .clickable { onToggleMute(VolumeStreamType.MEDIA) }
                                    .testTag("stream_mute_media"),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        when {
                                            mediaMuted -> R.drawable.ic_volume_off
                                            mediaState.percent < 50 -> R.drawable.ic_volume_down
                                            else -> R.drawable.ic_tile_volume
                                        }
                                    ),
                                    contentDescription = stringResource(R.string.cd_mute_toggle),
                                    tint = if (mediaMuted) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.label_media_volume),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (mediaMuted) {
                                        stringResource(R.string.label_muted)
                                    } else {
                                        stringResource(R.string.stream_media_desc)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Text(
                                text = if (mediaMuted) "0%" else "${mediaState.percent}%",
                                style = MaterialTheme.typography.displayMedium,
                                color = if (mediaMuted) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.testTag("media_volume_percent"),
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Slider(
                            value = if (mediaMuted) 0f else mediaState.percent.toFloat(),
                            onValueChange = { onSetStreamPercent(VolumeStreamType.MEDIA, it.roundToInt()) },
                            valueRange = 0f..100f,
                            enabled = !mediaState.isRestricted,
                            colors = SliderDefaults.colors(
                                thumbColor = if (mediaMuted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary,
                                activeTrackColor = if (mediaMuted) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("stream_slider_media"),
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Simple tactile - / Mute / + row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            FilledTonalButton(
                                onClick = { onStepMedia(-1) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("media_volume_down_button"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_minus),
                                    contentDescription = stringResource(R.string.cd_volume_down),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            Button(
                                onClick = { onToggleMute(VolumeStreamType.MEDIA) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (mediaMuted) {
                                        MaterialTheme.colorScheme.surfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    contentColor = if (mediaMuted) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onPrimary
                                    },
                                ),
                                modifier = Modifier
                                    .weight(1.4f)
                                    .height(48.dp)
                                    .testTag("media_mute_button"),
                            ) {
                                Icon(
                                    painter = painterResource(
                                        if (mediaMuted) R.drawable.ic_tile_volume else R.drawable.ic_volume_off
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (mediaMuted) {
                                        stringResource(R.string.btn_unmute)
                                    } else {
                                        stringResource(R.string.btn_mute)
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            }

                            FilledTonalButton(
                                onClick = { onStepMedia(+1) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("media_volume_up_button"),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_plus),
                                    contentDescription = stringResource(R.string.cd_volume_up),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }

                        if (uiState.isVolumeFixed) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.status_fixed_volume),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }

            // Quick Presets Pills
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_quick_presets),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 2.dp, vertical = 4.dp),
                    )
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(uiState.presets, key = { it.id }) { preset ->
                            val isActive = uiState.preferences.activePresetId == preset.id
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isActive) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                ),
                                onClick = { onApplyPreset(preset) },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("quick_preset_${preset.id}"),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(presetIconRes(preset.iconKey)),
                                        contentDescription = null,
                                        tint = if (isActive) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = preset.name,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (isActive) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Section Title
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 920.dp)
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.section_channels),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = stringResource(R.string.status_synced),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Remaining 5 Channels (Uniform Horizontal Sliders)
            if (isWide) {
                val rows = otherStreams.chunked(2)
                items(rows.size) { rowIndex ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 920.dp),
                    ) {
                        rows[rowIndex].forEach { type ->
                            val state = uiState.streams[type]
                            if (state != null) {
                                StreamChannelCard(
                                    state = state,
                                    onPercentChange = { onSetStreamPercent(type, it) },
                                    onToggleMute = { onToggleMute(type) },
                                    onOpenDndSettings = onOpenDndSettings,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                        if (rows[rowIndex].size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            } else {
                items(otherStreams, key = { it.key }) { type ->
                    val state = uiState.streams[type]
                    if (state != null) {
                        StreamChannelCard(
                            state = state,
                            onPercentChange = { onSetStreamPercent(type, it) },
                            onToggleMute = { onToggleMute(type) },
                            onOpenDndSettings = onOpenDndSettings,
                            modifier = Modifier.widthIn(max = 640.dp),
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }
}

fun presetIconRes(iconKey: String): Int = when (iconKey) {
    "mute" -> R.drawable.ic_volume_off
    "normal" -> R.drawable.ic_tile_volume
    "max" -> R.drawable.ic_stream_media
    "night" -> R.drawable.ic_moon
    else -> R.drawable.ic_sliders
}
