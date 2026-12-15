package com.renoko.app.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.renoko.app.data.BleWatchConnectionStatus
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.data.HealthConnectAvailability
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.SmartwatchSyncUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun smartwatchSummarySubtitle(
    state: SmartwatchSyncUiState,
    bleState: BleWatchUiState = BleWatchUiState()
): String {
    if (bleState.connectionStatus == BleWatchConnectionStatus.CONNECTED_LIVE_HR) {
        val watch = bleState.connectedWatchName ?: "Bluetooth watch"
        val hrText = bleState.liveHeartRateBpm?.let { " · $it bpm live" }.orEmpty()
        return "Connected to $watch$hrText"
    }
    if (state.isSyncing) return "Syncing vitals from your smartwatch..."
    return when (state.availability) {
        HealthConnectAvailability.AVAILABLE -> {
            if (state.hasAnyPermission) {
                val syncedAt = state.lastSyncedAtMs?.let {
                    " · Synced ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(it))}"
                }.orEmpty()
                "Connected · ${state.grantedCount}/${state.totalCount} vitals allowed$syncedAt"
            } else {
                "Sync Aolon, Pixel Watch, Galaxy Watch, Fitbit & more"
            }
        }
        HealthConnectAvailability.UPDATE_REQUIRED -> "Install Health Connect or scan via Bluetooth"
        HealthConnectAvailability.UNAVAILABLE -> "Scan via Bluetooth or log vitals manually"
    }
}

@Composable
fun ConnectedDevicesSheet(
    state: SmartwatchSyncUiState,
    onRefreshStatus: () -> Unit,
    onPermissionsResult: (Set<String>) -> Unit,
    onSyncNow: () -> Unit,
    onDismiss: () -> Unit,
    bleState: BleWatchUiState = BleWatchUiState(),
    onRefreshBleStatus: () -> Unit = {},
    onStartBleScan: () -> Unit = {},
    onStopBleScan: () -> Unit = {},
    onConnectBleWatch: (DiscoveredBleWatch) -> Unit = {},
    onDisconnectBleWatch: () -> Unit = {},
    onSaveLiveBleHeartRate: () -> Unit = {}
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current

    var selectedTab by remember { mutableIntStateOf(0) }
    val installedCompanionApps = remember(context) {
        HealthConnectManager.detectInstalledCompanionApps(context)
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = PermissionController.createRequestPermissionResultContract()
    ) { granted ->
        onPermissionsResult(granted)
    }

    LaunchedEffect(Unit) {
        onRefreshStatus()
        onRefreshBleStatus()
    }

    DisposableEffect(Unit) {
        onDispose { onStopBleScan() }
    }

    RenokoBottomSheet(
        title = "Smartwatches & devices",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RenokoSegmentedControl(
                options = listOf("Health Connect", "Bluetooth", "Watch alerts"),
                selectedIndex = selectedTab,
                onSelect = { index ->
                    selectedTab = index
                    if (index == 1) onRefreshBleStatus()
                },
                testTagPrefix = "smartwatch_hub_tab",
                modifier = Modifier.testTag("smartwatch_hub_tabs")
            )

            when (selectedTab) {
                0 -> {
                    // Status overview card
                    RenokoCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (state.hasAnyPermission) cs.primaryContainer else cs.surfaceVariant
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = RenokoIcons.Watch,
                                    contentDescription = null,
                                    tint = if (state.hasAnyPermission) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                val statusTitle = when {
                                    state.availability == HealthConnectAvailability.AVAILABLE && state.hasAnyPermission ->
                                        "Connected via Health Connect"
                                    state.availability == HealthConnectAvailability.AVAILABLE ->
                                        "Ready to connect"
                                    state.availability == HealthConnectAvailability.UPDATE_REQUIRED ->
                                        "Health Connect update required"
                                    else ->
                                        "Health Connect not available"
                                }
                                Text(
                                    text = statusTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "Works with Aolon (Da Fit, FitCloudPro, GloryFit), Pixel Watch, Galaxy Watch, Fitbit, Garmin, and Withings via Health Connect.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }

                    AolonCompanionGuideCard(
                        installedApps = installedCompanionApps,
                        forNotifications = false,
                        modifier = Modifier.testTag("aolon_companion_guide_card")
                    )

                    if (state.syncError != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = cs.errorContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = RenokoIcons.Alert,
                                    contentDescription = null,
                                    tint = cs.onErrorContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = state.syncError,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onErrorContainer
                                )
                            }
                        }
                    }

                    if (state.lastSyncMessage != null) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = cs.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = RenokoIcons.CheckCircle,
                                    contentDescription = null,
                                    tint = ext.success,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = state.lastSyncMessage,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onPrimaryContainer
                                )
                            }
                        }
                    }

                    if (state.availability == HealthConnectAvailability.AVAILABLE) {
                        RenokoCard {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Vitals Renoko can read",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
                                )
                                HealthConnectManager.VITAL_PERMISSIONS.forEachIndexed { idx, item ->
                                    val allowed = item.permission in state.grantedPermissions
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.label,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = cs.onSurface
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(999.dp),
                                            color = if (allowed) cs.primaryContainer else cs.surfaceVariant
                                        ) {
                                            Text(
                                                text = if (allowed) "Allowed" else "Not allowed",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (allowed) cs.onPrimaryContainer else cs.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                    if (idx < HealthConnectManager.VITAL_PERMISSIONS.lastIndex) {
                                        HorizontalDivider(color = ext.divider)
                                    }
                                }
                            }
                        }
                    }

                    if (state.isSyncing) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = cs.primary
                            )
                            Spacer(Modifier.size(10.dp))
                            Text(
                                text = "Fetching readings from Health Connect...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    when (state.availability) {
                        HealthConnectAvailability.AVAILABLE -> {
                            if (!state.hasAnyPermission) {
                                RenokoButton(
                                    label = "Connect smartwatch",
                                    icon = RenokoIcons.Watch,
                                    block = true,
                                    onClick = {
                                        // Synchronous launch inside onClick for Android 14+ BAL compliance.
                                        permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS)
                                    },
                                    modifier = Modifier.testTag("connect_smartwatch_button")
                                )
                            } else {
                                RenokoButton(
                                    label = if (state.isSyncing) "Syncing..." else "Sync watch vitals now",
                                    icon = RenokoIcons.Refresh,
                                    block = true,
                                    enabled = !state.isSyncing,
                                    onClick = onSyncNow,
                                    modifier = Modifier.testTag("sync_smartwatch_now_button")
                                )
                                if (!state.hasAllPermissions) {
                                    RenokoButton(
                                        label = "Allow remaining vitals",
                                        variant = RenokoButtonStyle.OUTLINED,
                                        block = true,
                                        onClick = {
                                            permissionLauncher.launch(HealthConnectManager.REQUIRED_PERMISSIONS)
                                        },
                                        modifier = Modifier.testTag("allow_remaining_vitals_button")
                                    )
                                }
                                RenokoButton(
                                    label = "Manage in Health Connect",
                                    variant = RenokoButtonStyle.OUTLINED,
                                    block = true,
                                    onClick = { HealthConnectManager.openHealthConnectSettings(context) },
                                    modifier = Modifier.testTag("manage_health_connect_button")
                                )
                            }
                        }

                        HealthConnectAvailability.UPDATE_REQUIRED -> {
                            RenokoButton(
                                label = "Install or update Health Connect",
                                icon = RenokoIcons.Watch,
                                block = true,
                                onClick = { HealthConnectManager.openHealthConnectPlayStore(context) },
                                modifier = Modifier.testTag("install_health_connect_button")
                            )
                        }

                        HealthConnectAvailability.UNAVAILABLE -> {
                            Text(
                                text = "This device does not support Android Health Connect. Switch to the Bluetooth tab to scan for watches directly, or log vitals manually.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                1 -> {
                    BluetoothWatchTabContent(
                        bleState = bleState,
                        onStartScan = onStartBleScan,
                        onStopScan = onStopBleScan,
                        onConnectWatch = onConnectBleWatch,
                        onDisconnectWatch = onDisconnectBleWatch,
                        onSaveLiveHeartRate = onSaveLiveBleHeartRate,
                        onSwitchToHealthConnect = { selectedTab = 0 }
                    )
                }

                else -> {
                    WatchRemindersTabContent(
                        installedApps = installedCompanionApps
                    )
                }
            }

            RenokoButton(
                label = "Close",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = onDismiss
            )
            Spacer(Modifier.height(4.dp))
        }
    }
}
