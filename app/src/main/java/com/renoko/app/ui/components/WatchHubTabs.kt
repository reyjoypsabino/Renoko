package com.renoko.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.renoko.app.data.BleWatchConnectionStatus
import com.renoko.app.data.BleWatchManager
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.data.InstalledCompanionApp
import com.renoko.app.notifications.KIND_MEDICINE
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.theme.LocalRenokoColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AolonCompanionGuideCard(
    installedApps: List<InstalledCompanionApp>,
    forNotifications: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current

    val guides = HealthConnectManager.WATCH_COMPANION_GUIDES
    val defaultGuideId = installedApps.firstOrNull()?.guide?.id ?: guides.first().id
    var selectedGuideId by remember(defaultGuideId) { mutableStateOf(defaultGuideId) }
    var expanded by remember(installedApps, forNotifications) {
        mutableStateOf(forNotifications || installedApps.isNotEmpty())
    }

    val selectedGuide = guides.firstOrNull { it.id == selectedGuideId } ?: guides.first()
    val installedMatch = installedApps.firstOrNull { it.guide.id == selectedGuide.id }
    val steps = if (forNotifications) selectedGuide.watchNotificationSteps else selectedGuide.healthConnectSteps

    RenokoCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { expanded = !expanded }
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = if (forNotifications) {
                            "Enable Renoko on your watch"
                        } else {
                            "Aolon & budget watch setup"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = if (installedApps.isNotEmpty()) {
                            "Detected on your phone: ${installedApps.joinToString { it.guide.displayName }}"
                        } else {
                            "Works with Da Fit, FitCloudPro, GloryFit, Aolon App & VeryFit"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (installedApps.isNotEmpty()) ext.success else cs.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = if (expanded) RenokoIcons.ChevronDown else RenokoIcons.ChevronRight,
                    contentDescription = if (expanded) "Collapse guide" else "Expand guide",
                    tint = cs.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        guides.forEach { guide ->
                            val isInstalled = installedApps.any { it.guide.id == guide.id }
                            FilterChip(
                                selected = guide.id == selectedGuide.id,
                                onClick = { selectedGuideId = guide.id },
                                label = {
                                    Text(
                                        if (isInstalled) "${guide.displayName} ✓" else guide.displayName
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = selectedGuide.commonModels,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        steps.forEachIndexed { idx, step ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = cs.primaryContainer
                                ) {
                                    Text(
                                        text = "${idx + 1}",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    if (installedMatch != null) {
                        RenokoButton(
                            label = "Open ${selectedGuide.displayName}",
                            variant = RenokoButtonStyle.OUTLINED,
                            block = true,
                            onClick = {
                                HealthConnectManager.openCompanionApp(context, installedMatch.installedPackageName)
                            },
                            modifier = Modifier.testTag("open_companion_app_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun BluetoothWatchTabContent(
    bleState: BleWatchUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onConnectWatch: (DiscoveredBleWatch) -> Unit,
    onDisconnectWatch: () -> Unit,
    onSaveLiveHeartRate: () -> Unit,
    onSwitchToHealthConnect: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current

    var permissionDenied by remember { mutableStateOf(false) }

    val blePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.isNotEmpty() && results.values.all { it }
        if (allGranted) {
            permissionDenied = false
            onStartScan()
        } else {
            permissionDenied = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watch_bluetooth_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (bleState.connectionStatus != BleWatchConnectionStatus.IDLE) {
            LiveBluetoothHeartRateCard(
                bleState = bleState,
                onSaveReading = onSaveLiveHeartRate,
                onDisconnect = onDisconnectWatch,
                onSwitchToHealthConnect = onSwitchToHealthConnect
            )
        }

        if (bleState.errorMessage != null) {
            RenokoBanner(
                text = bleState.errorMessage,
                kind = RenokoBannerKind.CRITICAL
            )
        } else if (permissionDenied) {
            RenokoBanner(
                text = "Nearby devices permission was denied. Allow Nearby devices in phone settings to scan for your watch.",
                kind = RenokoBannerKind.WARNING
            )
        } else if (bleState.statusMessage != null && bleState.connectionStatus == BleWatchConnectionStatus.IDLE) {
            RenokoBanner(
                text = bleState.statusMessage,
                kind = RenokoBannerKind.INFO
            )
        }

        if (!bleState.bleSupported) {
            RenokoBanner(
                text = "This device does not support Bluetooth Low Energy. You can still sync via Health Connect.",
                kind = RenokoBannerKind.WARNING
            )
        } else if (!bleState.bluetoothEnabled) {
            RenokoButton(
                label = "Turn on Bluetooth",
                icon = RenokoIcons.Watch,
                block = true,
                onClick = { BleWatchManager.openBluetoothSettings(context) },
                modifier = Modifier.testTag("ble_open_settings_button")
            )
        } else {
            RenokoButton(
                label = if (bleState.isScanning) "Stop scanning" else "Scan for smartwatches",
                icon = if (bleState.isScanning) RenokoIcons.Stop else RenokoIcons.Refresh,
                variant = if (bleState.isScanning) RenokoButtonStyle.OUTLINED else RenokoButtonStyle.PRIMARY,
                block = true,
                onClick = {
                    if (bleState.isScanning) {
                        onStopScan()
                    } else if (BleWatchManager.hasBluetoothPermissions(context)) {
                        permissionDenied = false
                        onStartScan()
                    } else {
                        blePermissionLauncher.launch(BleWatchManager.requiredBluetoothPermissions())
                    }
                },
                modifier = Modifier.testTag("ble_scan_button")
            )
        }

        if (bleState.isScanning) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = cs.primary
                )
                Spacer(Modifier.size(10.dp))
                Text(
                    text = "Looking for nearby & paired watches...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        if (bleState.discoveredWatches.isNotEmpty()) {
            RenokoCard(modifier = Modifier.testTag("ble_discovered_list_card")) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Nearby & paired Bluetooth devices",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)
                    )
                    bleState.discoveredWatches.forEachIndexed { idx, watch ->
                        val isConnected = bleState.connectedWatchAddress == watch.address &&
                            bleState.connectionStatus != BleWatchConnectionStatus.IDLE
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isConnected) { onConnectWatch(watch) }
                                .defaultMinSize(minHeight = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.Watch,
                                contentDescription = null,
                                tint = if (isConnected) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = watch.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = cs.onSurface
                                )
                                val badgeParts = buildList {
                                    if (watch.advertisesHeartRate) add("Heart-rate sensor")
                                    if (watch.isBonded) add("Paired")
                                    watch.rssi?.let { add("${it} dBm") }
                                }
                                Text(
                                    text = badgeParts.joinToString(" · ").ifEmpty { watch.address },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isConnected) cs.primaryContainer else cs.surfaceVariant
                            ) {
                                Text(
                                    text = if (isConnected) "Connected" else "Connect",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isConnected) cs.onPrimaryContainer else cs.onSurface,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        if (idx < bleState.discoveredWatches.lastIndex) {
                            HorizontalDivider(color = ext.divider)
                        }
                    }
                }
            }
        } else if (!bleState.isScanning) {
            Text(
                text = "Keep your Aolon watch awake nearby and tap Scan. Note: some Aolon models share vitals only through Da Fit, FitCloudPro, or GloryFit via Health Connect.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant
            )
        }
    }
}

@Composable
fun LiveBluetoothHeartRateCard(
    bleState: BleWatchUiState,
    onSaveReading: () -> Unit,
    onDisconnect: () -> Unit,
    onSwitchToHealthConnect: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current

    val pulseTransition = rememberInfiniteTransition(label = "ble_hr_pulse")
    val heartScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ble_hr_scale"
    )

    RenokoCard(modifier = modifier.testTag("ble_live_hr_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(
                            if (bleState.connectionStatus == BleWatchConnectionStatus.CONNECTED_LIVE_HR) {
                                cs.primaryContainer
                            } else {
                                cs.surfaceVariant
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (bleState.liveHeartRateBpm != null) RenokoIcons.Heart else RenokoIcons.Watch,
                        contentDescription = null,
                        tint = if (bleState.liveHeartRateBpm != null) cs.primary else cs.onSurfaceVariant,
                        modifier = Modifier
                            .size(22.dp)
                            .scale(if (bleState.liveHeartRateBpm != null) heartScale else 1f)
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = bleState.connectedWatchName ?: "Bluetooth watch",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    val sub = when (bleState.connectionStatus) {
                        BleWatchConnectionStatus.CONNECTING -> "Connecting over Bluetooth..."
                        BleWatchConnectionStatus.CONNECTED_LIVE_HR -> {
                            val batt = bleState.batteryPercent?.let { " · Battery $it%" }.orEmpty()
                            "Live Bluetooth heart rate$batt"
                        }
                        BleWatchConnectionStatus.CONNECTED_COMPANION_ONLY -> "Connected · Syncs vitals via companion app"
                        BleWatchConnectionStatus.ERROR -> bleState.errorMessage ?: "Connection interrupted"
                        BleWatchConnectionStatus.IDLE -> "Disconnected"
                    }
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }

            if (bleState.connectionStatus == BleWatchConnectionStatus.CONNECTED_LIVE_HR) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = bleState.liveHeartRateBpm?.toString() ?: "--",
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary,
                            modifier = Modifier.testTag("ble_live_bpm_value")
                        )
                        Text(
                            text = "bpm",
                            style = MaterialTheme.typography.titleMedium,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                    }
                    if (bleState.liveHeartRateBpm == null) {
                        Text(
                            text = "Measuring on watch...",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                if (bleState.statusMessage != null && bleState.statusMessage.startsWith("Saved")) {
                    Text(
                        text = bleState.statusMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.success
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RenokoButton(
                        label = if (bleState.isSavingReading) "Saving..." else "Save to Vitals",
                        icon = RenokoIcons.Check,
                        enabled = bleState.liveHeartRateBpm != null && !bleState.isSavingReading,
                        onClick = onSaveReading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ble_save_hr_button")
                    )
                    RenokoButton(
                        label = "Disconnect",
                        variant = RenokoButtonStyle.OUTLINED,
                        onClick = onDisconnect,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ble_disconnect_button")
                    )
                }
            } else if (bleState.connectionStatus == BleWatchConnectionStatus.CONNECTED_COMPANION_ONLY) {
                Text(
                    text = bleState.statusMessage
                        ?: "This watch model sends heart rate, SpO2, and blood pressure through its companion app (like Da Fit or FitCloudPro) instead of open Bluetooth GATT.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (onSwitchToHealthConnect != null) {
                        RenokoButton(
                            label = "Health Connect guide",
                            onClick = onSwitchToHealthConnect,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ble_switch_to_hc_button")
                        )
                    }
                    RenokoButton(
                        label = "Disconnect",
                        variant = RenokoButtonStyle.OUTLINED,
                        onClick = onDisconnect,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("ble_disconnect_button")
                    )
                }
            } else if (bleState.connectionStatus == BleWatchConnectionStatus.CONNECTING) {
                RenokoButton(
                    label = "Cancel",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = onDisconnect,
                    modifier = Modifier.testTag("ble_disconnect_button")
                )
            }
        }
    }
}

@Composable
internal fun WatchRemindersTabContent(
    installedApps: List<InstalledCompanionApp>
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current

    val notificationsAllowed = remember {
        RenokoReminderScheduler.hasNotificationPermission(context)
    }
    var testSent by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("watch_reminders_tab_content"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        RenokoCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (notificationsAllowed) RenokoIcons.CheckCircle else RenokoIcons.Alert,
                        contentDescription = null,
                        tint = if (notificationsAllowed) ext.success else ext.warning,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = if (notificationsAllowed) {
                            "Watch reminders ready"
                        } else {
                            "Turn on Renoko notifications first"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                }
                Text(
                    text = "Renoko sends watch-ready medicine and check-up reminders. Turn on Renoko inside your watch app's notification settings so alerts buzz on your wrist even when your phone is in your pocket.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        AolonCompanionGuideCard(
            installedApps = installedApps,
            forNotifications = true,
            modifier = Modifier.testTag("watch_reminders_guide_card")
        )

        RenokoButton(
            label = "Send test alert to watch",
            icon = RenokoIcons.Bell,
            block = true,
            onClick = {
                val ok = RenokoReminderScheduler.showTestReminderNotification(
                    context = context,
                    kind = KIND_MEDICINE
                )
                testSent = ok
                feedback = if (ok) {
                    "Test alert sent — check your watch wrist and tap Stop when done."
                } else {
                    "Turn on Renoko notifications in Profile → Notifications first."
                }
            },
            modifier = Modifier.testTag("watch_test_reminder_button")
        )

        if (testSent) {
            RenokoButton(
                label = "Stop test alert",
                icon = RenokoIcons.Stop,
                variant = RenokoButtonStyle.DANGER,
                block = true,
                onClick = {
                    RenokoReminderScheduler.stopTestReminderNotification(context)
                    testSent = false
                    feedback = "Test alert stopped."
                },
                modifier = Modifier.testTag("watch_stop_test_reminder_button")
            )
        }

        if (feedback != null) {
            RenokoBanner(
                text = feedback!!,
                kind = if (testSent) RenokoBannerKind.INFO else RenokoBannerKind.WARNING
            )
        }
        Spacer(Modifier.height(2.dp))
    }
}
