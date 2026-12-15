package com.renoko.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.renoko.app.R
import com.renoko.app.data.BpTarget
import com.renoko.app.data.VitalRecord
import com.renoko.app.ui.components.ConnectedDevicesSheet
import com.renoko.app.ui.components.EmptyStateCard
import com.renoko.app.ui.components.RenokoBottomSheet
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoListRow
import com.renoko.app.ui.components.RenokoSparkline
import com.renoko.app.ui.components.WeekSummarySheet
import com.renoko.app.ui.components.shareDoctorSummary
import com.renoko.app.data.BleMeasurementType
import com.renoko.app.data.BleWatchConnectionStatus
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.ui.components.LiveBluetoothHeartRateCard
import com.renoko.app.ui.components.smartwatchSummarySubtitle
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.RenokoUiState
import com.renoko.app.viewmodel.SmartwatchSyncUiState
import java.text.SimpleDateFormat
import java.util.Locale

private data class VitalSpec(
    val type: String,
    val label: String,
    val unit: String,
    val hint: String,
    val icon: ImageVector,
    val placeholder: String
)

private fun vitalSpecs(): List<VitalSpec> = listOf(
    VitalSpec("blood-pressure", "Blood pressure", "mmHg", "Top and bottom number, from a cuff", RenokoIcons.Heart, "120 / 80"),
    VitalSpec("blood-sugar", "Blood sugar", "mg/dL", "From a glucose meter", RenokoIcons.Drop, "98"),
    VitalSpec("weight", "Weight", "kg", "From a scale", RenokoIcons.Scale, "68.5"),
    VitalSpec("heart-rate", "Heart rate", "bpm", "Pulse, beats per minute", RenokoIcons.Pulse, "72"),
    VitalSpec("blood-oxygen", "Blood oxygen", "%", "From a finger clip (pulse oximeter)", RenokoIcons.Drop, "98")
)

/** Exact Figma "vitals / default" (22:2) matching src/features/vitals/vitals-screen.tsx. */
@Composable
fun VitalsScreen(
    uiState: RenokoUiState,
    smartwatchState: SmartwatchSyncUiState = SmartwatchSyncUiState(),
    onRefreshSmartwatchStatus: () -> Unit = {},
    onSmartwatchPermissionsResult: (Set<String>) -> Unit = {},
    onSyncSmartwatchVitals: () -> Unit = {},
    bleWatchState: BleWatchUiState = BleWatchUiState(),
    onRefreshBleStatus: () -> Unit = {},
    onStartBleScan: () -> Unit = {},
    onStopBleScan: () -> Unit = {},
    onConnectBleWatch: (DiscoveredBleWatch) -> Unit = {},
    onDisconnectBleWatch: () -> Unit = {},
    onSaveLiveBleHeartRate: () -> Unit = {},
    onTriggerBleMeasurement: (BleMeasurementType) -> Unit = {},
    onStopBleMeasurement: () -> Unit = {},
    onAskRenoko: (prompt: String) -> Unit,
    onAddBloodPressure: (systolic: Int, diastolic: Int, pulse: Int?, onDone: () -> Unit) -> Unit,
    onAddSingleVital: (type: String, value: Double, unit: String, onDone: () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    val specs = remember { vitalSpecs() }
    var showTypePicker by remember { mutableStateOf(false) }
    var addDialogType by remember { mutableStateOf<String?>(null) }
    var historyDialogType by remember { mutableStateOf<String?>(null) }
    var showDevicesInfo by remember { mutableStateOf(false) }
    var showWeekSummary by remember { mutableStateOf(false) }

    val bpTarget = uiState.profile?.targets?.bloodPressure
    val grouped = remember(uiState.vitals, specs) {
        specs.mapNotNull { spec ->
            val readings = uiState.vitals.filter { it.type == spec.type }
            if (readings.isEmpty()) null else spec to readings
        }
    }

    val allInTarget = remember(grouped, bpTarget) {
        val statuses = grouped.mapNotNull { (_, list) -> list.firstOrNull()?.isInTarget(bpTarget) }
        statuses.any { it } && statuses.all { it }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 17.dp, vertical = 0.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Vitals",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                RenokoButton(
                    label = "Add",
                    icon = RenokoIcons.Plus,
                    onClick = { showTypePicker = true },
                    modifier = Modifier.testTag("add_vital_button")
                )
            }
        }

        if (allInTarget) {
            item {
                RenokoCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.mascot_vitals_good),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(width = 200.dp, height = 208.dp)
                                .align(Alignment.CenterHorizontally)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.CheckCircle,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "All in your target range",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Bold,
                                color = ext.success
                            )
                        }
                        Text(
                            text = "Your latest readings are all inside the ranges you and your doctor set. Renoko does not diagnose. Keep following your doctor's advice.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Smartwatch / Android Health Connect + Bluetooth integration row
        item {
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.Watch,
                    title = if (smartwatchState.hasAnyPermission || bleWatchState.connectionStatus != BleWatchConnectionStatus.IDLE) {
                        "Watches, BP cuffs & devices"
                    } else {
                        "Connect a watch, BP cuff or device"
                    },
                    subtitle = smartwatchSummarySubtitle(smartwatchState, bleWatchState),
                    showDivider = smartwatchState.hasAnyPermission,
                    onClick = { showDevicesInfo = true },
                    modifier = Modifier.testTag("vitals_connect_watch_row")
                )
                if (smartwatchState.hasAnyPermission) {
                    RenokoListRow(
                        icon = RenokoIcons.Refresh,
                        title = if (smartwatchState.isSyncing) "Syncing device vitals..." else "Sync device vitals now",
                        subtitle = smartwatchState.lastSyncMessage
                            ?: smartwatchState.syncError
                            ?: "Fetch latest watch & BP cuff readings from Health Connect",
                        showDivider = false,
                        onClick = { if (!smartwatchState.isSyncing) onSyncSmartwatchVitals() },
                        modifier = Modifier.testTag("vitals_quick_sync_watch_row")
                    )
                }
            }
        }

        if (bleWatchState.connectionStatus != BleWatchConnectionStatus.IDLE) {
            item {
                LiveBluetoothHeartRateCard(
                    bleState = bleWatchState,
                    onSaveReading = onSaveLiveBleHeartRate,
                    onDisconnect = onDisconnectBleWatch,
                    onSwitchToHealthConnect = { showDevicesInfo = true },
                    onTriggerMeasurement = onTriggerBleMeasurement,
                    onStopMeasurement = onStopBleMeasurement,
                    onQuickLogSpO2 = { addDialogType = "blood-oxygen" }
                )
            }
        }

        if (grouped.isEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                EmptyStateCard(
                    mascotRes = R.drawable.mascot_default,
                    title = "No readings yet",
                    description = "Tap Add to save your first reading: blood pressure, blood sugar, weight, heart rate or blood oxygen."
                )
            }
        } else {
            items(grouped, key = { it.first.type }) { (spec, readings) ->
                ExpoVitalCard(
                    spec = spec,
                    latest = readings.first(),
                    trendValues = readings.take(10).reversed().mapNotNull { r ->
                        if (r.type == "blood-pressure") r.systolic?.toDouble() else r.value
                    },
                    bpTarget = bpTarget,
                    onClick = { historyDialogType = spec.type }
                )
            }
        }

        // Figma summary card: "See your week" + "Share readings with my doctor" + contextual AI guide
        item {
            Spacer(Modifier.height(8.dp))
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.ChartBars,
                    title = "See your week",
                    subtitle = "Doses taken and readings, last 7 days",
                    onClick = { showWeekSummary = true }
                )
                RenokoListRow(
                    icon = RenokoIcons.Share,
                    title = "Share readings with my doctor",
                    subtitle = "Share a summary of the last 30 days",
                    onClick = { shareDoctorSummary(context, uiState) }
                )
                RenokoListRow(
                    icon = RenokoIcons.Chat,
                    title = if (grouped.isNotEmpty()) {
                        "Ask Renoko about my readings"
                    } else {
                        "Ask Renoko how to measure vitals"
                    },
                    subtitle = if (grouped.isNotEmpty()) {
                        "Plain-language explanation and questions for your doctor"
                    } else {
                        "Tips for taking accurate blood pressure and vital readings at home"
                    },
                    showDivider = false,
                    onClick = {
                        val prompt = if (grouped.isNotEmpty()) {
                            "Can you explain my latest vital readings in plain words, note any trends, and suggest questions for my doctor?"
                        } else {
                            "How do I take accurate blood pressure and vital readings at home and log them in Renoko?"
                        }
                        onAskRenoko(prompt)
                    },
                    modifier = Modifier.testTag("vitals_ask_renoko_row")
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.vitals_disclaimer),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 12.dp, bottom = 24.dp)
            )
        }
    }

    // Figma BottomSheet "What do you want to add?"
    if (showTypePicker) {
        RenokoBottomSheet(
            title = "What do you want to add?",
            onDismiss = { showTypePicker = false }
        ) {
            RenokoCard {
                specs.forEachIndexed { idx, spec ->
                    RenokoListRow(
                        icon = spec.icon,
                        title = spec.label,
                        subtitle = spec.hint,
                        showDivider = idx < specs.lastIndex,
                        onClick = {
                            showTypePicker = false
                            addDialogType = spec.type
                        },
                        modifier = Modifier.testTag("pick_vital_${spec.type}")
                    )
                }
            }
            RenokoButton(
                label = "Cancel",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = { showTypePicker = false }
            )
        }
    }

    if (showDevicesInfo) {
        ConnectedDevicesSheet(
            state = smartwatchState,
            onRefreshStatus = onRefreshSmartwatchStatus,
            onPermissionsResult = onSmartwatchPermissionsResult,
            onSyncNow = onSyncSmartwatchVitals,
            onDismiss = { showDevicesInfo = false },
            bleState = bleWatchState,
            onRefreshBleStatus = onRefreshBleStatus,
            onStartBleScan = onStartBleScan,
            onStopBleScan = onStopBleScan,
            onConnectBleWatch = onConnectBleWatch,
            onDisconnectBleWatch = onDisconnectBleWatch,
            onSaveLiveBleHeartRate = onSaveLiveBleHeartRate,
            onTriggerBleMeasurement = onTriggerBleMeasurement,
            onStopBleMeasurement = onStopBleMeasurement,
            onQuickLogSpO2 = {
                showDevicesInfo = false
                addDialogType = "blood-oxygen"
            }
        )
    }

    if (showWeekSummary) {
        WeekSummarySheet(
            uiState = uiState,
            onShare = { shareDoctorSummary(context, uiState) },
            onDismiss = { showWeekSummary = false }
        )
    }

    historyDialogType?.let { type ->
        val spec = specs.first { it.type == type }
        val readings = uiState.vitals.filter { it.type == type }
        AlertDialog(
            onDismissRequest = { historyDialogType = null },
            title = { Text(spec.label, style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    readings.take(15).forEachIndexed { idx, reading ->
                        val dateText = reading.measuredAt?.toDate()?.let {
                            SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(it)
                        } ?: "Just now"
                        Column {
                            Text(reading.displayValue(), style = MaterialTheme.typography.titleMedium)
                            val sourceSuffix = if (reading.source == "device") {
                                " · ${reading.sourceLabel?.takeIf { it.isNotBlank() } ?: "Smartwatch"}"
                            } else ""
                            Text(
                                text = dateText + (reading.pulse?.let { " · Pulse $it bpm" } ?: "") + sourceSuffix,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (idx < readings.take(15).lastIndex) {
                            HorizontalDivider(color = ext.divider)
                        }
                    }
                }
            },
            confirmButton = {
                RenokoButton(
                    label = "Add reading",
                    icon = RenokoIcons.Plus,
                    onClick = {
                        historyDialogType = null
                        addDialogType = type
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { historyDialogType = null }) { Text("Close") }
            }
        )
    }

    addDialogType?.let { type ->
        AddVitalDialog(
            spec = specs.first { it.type == type },
            onDismiss = { addDialogType = null },
            onSaveBloodPressure = { sys, dia, pulse ->
                onAddBloodPressure(sys, dia, pulse) {
                    addDialogType = null
                }
            },
            onSaveSingle = { vType, value, unit ->
                onAddSingleVital(vType, value, unit) {
                    addDialogType = null
                }
            }
        )
    }
}

/** Figma "Lists and rows/Vital reading card": 40dp circular avatar, bold value + unit baseline, target line, Sparkline. */
@Composable
private fun ExpoVitalCard(
    spec: VitalSpec,
    latest: VitalRecord,
    trendValues: List<Double>,
    bpTarget: BpTarget?,
    onClick: () -> Unit
) {
    val ext = LocalRenokoColors.current
    val inTarget = latest.isInTarget(bpTarget)
    val valueNumber = if (latest.type == "blood-pressure") {
        "${latest.systolic ?: 0}/${latest.diastolic ?: 0}"
    } else {
        val v = latest.value ?: 0.0
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
    }
    val timeText = latest.measuredAt?.toDate()?.let {
        SimpleDateFormat("MMM d · h:mm a", Locale.getDefault()).format(it)
    } ?: "Just now"

    RenokoCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("vital_summary_${spec.type}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = spec.icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = spec.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = valueNumber,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = latest.unit,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 3.dp)
                    )
                }
                Text(
                    text = timeText + (latest.pulse?.let { " · Pulse $it bpm" } ?: ""),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (latest.source == "device") {
                    Row(
                        modifier = Modifier.padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Watch,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "Synced from ${latest.sourceLabel?.takeIf { it.isNotBlank() } ?: "Smartwatch"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                if (inTarget != null) {
                    Row(
                        modifier = Modifier.padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (inTarget) RenokoIcons.Check else RenokoIcons.Alert,
                            contentDescription = null,
                            tint = if (inTarget) ext.success else ext.warning,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (inTarget) "In your target range" else "Outside your target range",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (inTarget) ext.success else ext.warning
                        )
                    }
                }
            }

            if (trendValues.size >= 2) {
                RenokoSparkline(values = trendValues)
            } else {
                Icon(
                    imageVector = RenokoIcons.ChevronRight,
                    contentDescription = "Open ${spec.label}",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun AddVitalDialog(
    spec: VitalSpec,
    onDismiss: () -> Unit,
    onSaveBloodPressure: (systolic: Int, diastolic: Int, pulse: Int?) -> Unit,
    onSaveSingle: (type: String, value: Double, unit: String) -> Unit
) {
    var systolicText by remember { mutableStateOf("") }
    var diastolicText by remember { mutableStateOf("") }
    var pulseText by remember { mutableStateOf("") }
    var singleValueText by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add ${spec.label.lowercase()}", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (spec.type == "blood-pressure") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = systolicText,
                            onValueChange = { systolicText = it.filter(Char::isDigit); errorText = null },
                            label = { Text("Top (systolic)") },
                            placeholder = { Text("120") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bp_systolic_input")
                        )
                        OutlinedTextField(
                            value = diastolicText,
                            onValueChange = { diastolicText = it.filter(Char::isDigit); errorText = null },
                            label = { Text("Bottom (diastolic)") },
                            placeholder = { Text("80") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("bp_diastolic_input")
                        )
                    }
                    OutlinedTextField(
                        value = pulseText,
                        onValueChange = { pulseText = it.filter(Char::isDigit); errorText = null },
                        label = { Text("Pulse in bpm (optional)") },
                        placeholder = { Text("72") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = singleValueText,
                        onValueChange = { singleValueText = it; errorText = null },
                        label = { Text("${spec.label} (${spec.unit})") },
                        placeholder = { Text(spec.placeholder) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("single_vital_value_input")
                    )
                }

                if (errorText != null) {
                    Text(
                        text = errorText!!,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            RenokoButton(
                label = "Save",
                onClick = {
                    if (spec.type == "blood-pressure") {
                        val sys = systolicText.toIntOrNull()
                        val dia = diastolicText.toIntOrNull()
                        val pulse = pulseText.toIntOrNull()
                        when {
                            sys == null || sys !in 40..300 ->
                                errorText = "Enter top number between 40 and 300."
                            dia == null || dia !in 20..200 ->
                                errorText = "Enter bottom number between 20 and 200."
                            sys <= dia ->
                                errorText = "Top number must be higher than bottom number."
                            pulseText.isNotBlank() && (pulse == null || pulse !in 20..300) ->
                                errorText = "Pulse must be between 20 and 300 bpm."
                            else -> onSaveBloodPressure(sys, dia, pulse)
                        }
                    } else {
                        val parsed = singleValueText.trim().toDoubleOrNull()
                        if (parsed == null || parsed < 0.0 || parsed > 1000.0) {
                            errorText = "Enter a valid number between 0 and 1000."
                        } else {
                            onSaveSingle(spec.type, parsed, spec.unit)
                        }
                    }
                },
                modifier = Modifier.testTag("save_vital_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
