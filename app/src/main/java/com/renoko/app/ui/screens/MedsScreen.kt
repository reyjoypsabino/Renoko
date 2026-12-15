package com.renoko.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.app.TimePickerDialog
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.renoko.app.R
import com.renoko.app.data.AppointmentRecord
import com.renoko.app.data.MedicineRecord
import com.renoko.app.ui.components.EmptyStateCard
import com.renoko.app.ui.components.MascotBannerCard
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoListRow
import com.renoko.app.ui.components.RenokoProgressBar
import com.renoko.app.ui.components.RenokoSegmentedControl
import com.renoko.app.ui.components.SectionHeader
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.RenokoUiState
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

private val TIME_REGEX = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
private const val FREE_REMINDER_LIMIT = 2

/** Exact Figma "meds / list" (21:229) and "meds / checkups" matching src/features/meds/meds-screen.tsx. */
@Composable
fun MedsScreen(
    uiState: RenokoUiState,
    selectedSegment: Int,
    onSegmentSelected: (Int) -> Unit,
    onOpenScanPrescription: () -> Unit,
    onAskRenoko: (sourceScreen: String, prompt: String) -> Unit,
    onAddMedicine: (
        name: String,
        strength: String,
        form: String,
        amount: String,
        food: String,
        times: List<String>,
        pillsLeft: Int?,
        notes: String?,
        onDone: () -> Unit
    ) -> Unit,
    onToggleReminders: (String, Boolean) -> Unit,
    onDeleteMedicine: (String) -> Unit,
    onAddAppointment: (
        doctor: String,
        reason: String?,
        place: String?,
        startsAt: Date,
        reminder: String,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteAppointment: (String) -> Unit,
    onOpenRenokoPlus: () -> Unit = {},
    onMarkMedicineCompleted: (String) -> Unit = {},
    onRefillMedicine: (medicineId: String, pillsLeft: Int?, durationDays: Int?) -> Unit = { _, _, _ -> },
    onClearPastAppointments: () -> Unit = {},
    onAddMedicineWithEndDate: ((
        name: String,
        strength: String,
        form: String,
        amount: String,
        food: String,
        times: List<String>,
        pillsLeft: Int?,
        notes: String?,
        endDate: String?,
        onDone: () -> Unit
    ) -> Unit)? = null
) {
    val ext = LocalRenokoColors.current
    var showAddMedicine by remember { mutableStateOf(false) }
    var showAddAppointment by remember { mutableStateOf(false) }
    var activeMedicine by remember { mutableStateOf<MedicineRecord?>(null) }
    var confirmRemoveAppointment by remember { mutableStateOf<AppointmentRecord?>(null) }

    val (completedMedicines, activeMedicines) = remember(uiState.medicines, uiState.doseRecords) {
        uiState.medicines.partition { it.isCourseCompleted(uiState.doseRecords) }
    }
    val usedReminders = activeMedicines.count { it.remindersOn }

    val (pastAppointments, upcomingAppointments) = remember(uiState.appointments) {
        val now = System.currentTimeMillis()
        uiState.appointments.partition { it.isPast(now) }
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Meds",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        item {
            RenokoSegmentedControl(
                options = listOf("Medications", "Check-ups"),
                selectedIndex = selectedSegment,
                onSelect = onSegmentSelected,
                testTagPrefix = "segment_meds"
            )
            Spacer(Modifier.height(12.dp))
        }

        if (selectedSegment == 0) {
            // Figma Reminder Quota Card with ProgressBar (meds-screen.tsx lines 43-51)
            item {
                RenokoCard(
                    modifier = Modifier.testTag("meds_plus_quota_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onOpenRenokoPlus)
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "$usedReminders of $FREE_REMINDER_LIMIT free reminders used",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        RenokoProgressBar(
                            progress = (usedReminders.toFloat() / FREE_REMINDER_LIMIT.toFloat()).coerceIn(0f, 1f)
                        )
                        Text(
                            text = "Renoko Plus gives you unlimited reminders.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                if (activeMedicines.isNotEmpty()) {
                    RenokoCard {
                        activeMedicines.forEachIndexed { idx, med ->
                            ExpoMedicineRow(
                                med = med,
                                isCompleted = false,
                                completionLabel = null,
                                onClick = { activeMedicine = med }
                            )
                            if (idx < activeMedicines.lastIndex) {
                                HorizontalDivider(color = ext.divider)
                            }
                        }
                    }
                } else if (completedMedicines.isEmpty()) {
                    EmptyStateCard(
                        mascotRes = R.drawable.mascot_reminder,
                        title = "No medicines yet",
                        description = "Add one and Renoko will remind you when it is time to take it."
                    )
                } else {
                    EmptyStateCard(
                        mascotRes = R.drawable.mascot_vitals_good,
                        title = "All prescribed medicines completed",
                        description = "You have finished all currently tracked prescriptions. Check completed medicines below or add a new prescription."
                    )
                }
            }

            if (completedMedicines.isNotEmpty()) {
                item {
                    SectionHeader("Completed prescriptions")
                }
                item {
                    RenokoCard(modifier = Modifier.testTag("completed_medicines_section")) {
                        completedMedicines.forEachIndexed { idx, med ->
                            ExpoMedicineRow(
                                med = med,
                                isCompleted = true,
                                completionLabel = med.completionReason(uiState.doseRecords),
                                onClick = { activeMedicine = med }
                            )
                            if (idx < completedMedicines.lastIndex) {
                                HorizontalDivider(color = ext.divider)
                            }
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    RenokoButton(
                        label = "Scan prescription",
                        icon = RenokoIcons.Scan,
                        block = true,
                        onClick = onOpenScanPrescription,
                        modifier = Modifier.testTag("scan_prescription_button")
                    )
                    RenokoButton(
                        label = "Add medicine manually",
                        icon = RenokoIcons.Plus,
                        variant = RenokoButtonStyle.OUTLINED,
                        block = true,
                        onClick = { showAddMedicine = true },
                        modifier = Modifier.testTag("add_meds_or_checkup_button")
                    )
                }
            }

            item {
                RenokoCard {
                    RenokoListRow(
                        icon = RenokoIcons.Chat,
                        title = if (uiState.medicines.isNotEmpty()) {
                            "Ask Renoko about my medicines"
                        } else {
                            "Need help adding medicines?"
                        },
                        subtitle = if (uiState.medicines.isNotEmpty()) {
                            "Review food timing, daily routine, and pharmacist questions"
                        } else {
                            "Renoko can walk you through scanning or setting reminders"
                        },
                        showDivider = false,
                        onClick = {
                            val prompt = if (uiState.medicines.isNotEmpty()) {
                                "Can you review my saved medicines, their food rules, and give me simple tips to stay consistent each day?"
                            } else {
                                "How can I scan my prescription or add my medicines safely in Renoko?"
                            }
                            onAskRenoko("Meds", prompt)
                        },
                        modifier = Modifier.testTag("meds_ask_renoko_row")
                    )
                }
            }
        } else {
            if (upcomingAppointments.isNotEmpty()) {
                val next = upcomingAppointments.first()
                item {
                    val bannerTitle = next.startsAt?.toDate()?.let { date ->
                        val local = date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate()
                        val days = ChronoUnit.DAYS.between(LocalDate.now(), local)
                        when {
                            days <= 0L -> "Check-up today"
                            days == 1L -> "Check-up tomorrow"
                            else -> "Check-up in $days days"
                        }
                    } ?: "Upcoming check-up"
                    val whenText = next.startsAt?.toDate()?.let {
                        SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(it)
                    } ?: ""
                    MascotBannerCard(
                        mascotRes = R.drawable.mascot_checkup,
                        title = bannerTitle,
                        subtitle = "$whenText with ${next.doctor}"
                    )
                }

                item {
                    RenokoCard {
                        upcomingAppointments.forEachIndexed { idx, appt ->
                            ExpoCheckupRow(
                                appointment = appt,
                                isPast = false,
                                onRemoveClick = { confirmRemoveAppointment = appt }
                            )
                            if (idx < upcomingAppointments.lastIndex) {
                                HorizontalDivider(color = ext.divider)
                            }
                        }
                    }
                }
            } else {
                item {
                    EmptyStateCard(
                        mascotRes = R.drawable.mascot_checkup,
                        title = "No upcoming check-ups",
                        description = "Add your next doctor visit and Renoko will remind you before it."
                    )
                }
            }

            item {
                RenokoButton(
                    label = "Add check-up",
                    icon = RenokoIcons.Plus,
                    block = true,
                    onClick = { showAddAppointment = true },
                    modifier = Modifier.testTag("add_meds_or_checkup_button")
                )
            }

            if (pastAppointments.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionHeader("Past check-ups")
                        TextButton(
                            onClick = onClearPastAppointments,
                            modifier = Modifier.testTag("clear_past_checkups_button")
                        ) {
                            Text(
                                text = "Clear all",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
                item {
                    RenokoCard(modifier = Modifier.testTag("past_checkups_section")) {
                        pastAppointments.forEachIndexed { idx, appt ->
                            ExpoCheckupRow(
                                appointment = appt,
                                isPast = true,
                                onRemoveClick = { confirmRemoveAppointment = appt }
                            )
                            if (idx < pastAppointments.lastIndex) {
                                HorizontalDivider(color = ext.divider)
                            }
                        }
                    }
                }
            }

            item {
                RenokoCard {
                    RenokoListRow(
                        icon = RenokoIcons.Chat,
                        title = if (upcomingAppointments.isNotEmpty()) {
                            "Prepare for my check-up with Renoko"
                        } else {
                            "What to ask at my next check-up"
                        },
                        subtitle = "Create a short list of questions from your medicines and readings",
                        showDivider = false,
                        onClick = {
                            val prompt = if (upcomingAppointments.isNotEmpty()) {
                                "Help me prepare a short, calm checklist of questions and health notes to bring to my upcoming check-up."
                            } else {
                                "What are helpful questions and health records to prepare before a routine doctor check-up?"
                            }
                            onAskRenoko("Check-ups", prompt)
                        },
                        modifier = Modifier.testTag("checkups_ask_renoko_row")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    val currentDetail = activeMedicine?.let { sel ->
        uiState.medicines.firstOrNull { it.id == sel.id }
    }
    if (currentDetail != null) {
        val isDetailCompleted = currentDetail.isCourseCompleted(uiState.doseRecords)
        MedicineDetailDialog(
            med = currentDetail,
            isCompleted = isDetailCompleted,
            completionLabel = currentDetail.completionReason(uiState.doseRecords),
            onToggleReminders = { onToggleReminders(currentDetail.id, it) },
            onMarkCompleted = {
                onMarkMedicineCompleted(currentDetail.id)
                activeMedicine = null
            },
            onRefill = { pills, days ->
                onRefillMedicine(currentDetail.id, pills, days)
                activeMedicine = null
            },
            onDelete = {
                onDeleteMedicine(currentDetail.id)
                activeMedicine = null
            },
            onDismiss = { activeMedicine = null }
        )
    }

    confirmRemoveAppointment?.let { appt ->
        AlertDialog(
            onDismissRequest = { confirmRemoveAppointment = null },
            title = { Text("Remove this check-up?", style = MaterialTheme.typography.titleLarge) },
            text = { Text("Check-up with ${appt.doctor}", style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteAppointment(appt.id)
                        confirmRemoveAppointment = null
                    }
                ) {
                    Text("Remove", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveAppointment = null }) { Text("Keep") }
            }
        )
    }

    if (showAddMedicine) {
        AddMedicineDialog(
            onDismiss = { showAddMedicine = false },
            onSave = { name, strength, form, amount, food, times, pillsLeft, notes, endDate ->
                if (onAddMedicineWithEndDate != null) {
                    onAddMedicineWithEndDate(name, strength, form, amount, food, times, pillsLeft, notes, endDate) {
                        showAddMedicine = false
                    }
                } else {
                    onAddMedicine(name, strength, form, amount, food, times, pillsLeft, notes) {
                        showAddMedicine = false
                    }
                }
            }
        )
    }

    if (showAddAppointment) {
        AddAppointmentDialog(
            onDismiss = { showAddAppointment = false },
            onSave = { doctor, reason, place, startsAt, reminder ->
                onAddAppointment(doctor, reason, place, startsAt, reminder) {
                    showAddAppointment = false
                }
            }
        )
    }
}

@Composable
private fun ExpoMedicineRow(
    med: MedicineRecord,
    isCompleted: Boolean,
    completionLabel: String?,
    onClick: () -> Unit
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme
    val lowStock = !isCompleted && med.pillsLeft != null && med.pillsLeft in 1..10
    val displayName = listOf(med.name, med.strength)
        .filter { it.isNotBlank() && !med.name.contains(med.strength, ignoreCase = true) }
        .ifEmpty { listOf(med.name) }
        .joinToString(" ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .testTag("medicine_card_${med.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isCompleted) ext.success.copy(alpha = 0.14f) else cs.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isCompleted) RenokoIcons.CheckCircle else RenokoIcons.Pill,
                contentDescription = null,
                tint = if (isCompleted) ext.success else cs.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCompleted) FontWeight.SemiBold else FontWeight.Normal,
                color = cs.onSurface
            )
            if (isCompleted) {
                Text(
                    text = completionLabel ?: "All prescribed doses consumed",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = ext.success
                )
            } else {
                Text(
                    text = med.scheduleSummary(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }
        }
        if (isCompleted) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ext.success.copy(alpha = 0.14f),
                modifier = Modifier.testTag("medicine_completed_badge_${med.id}")
            ) {
                Text(
                    text = "Completed",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.success,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        } else if (lowStock) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = RenokoIcons.Alert,
                    contentDescription = null,
                    tint = ext.warning,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${med.pillsLeft} left",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.warning
                )
            }
        }
        Icon(
            imageVector = RenokoIcons.ChevronRight,
            contentDescription = "Details for ${med.name}",
            tint = cs.onSurface,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ExpoCheckupRow(
    appointment: AppointmentRecord,
    isPast: Boolean,
    onRemoveClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val dateText = appointment.startsAt?.toDate()?.let {
        SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(it)
    } ?: "Date pending"
    val subtitle = listOfNotNull(
        if (isPast) "Passed · $dateText" else dateText,
        appointment.place?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp)
            .testTag("appointment_card_${appointment.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(if (isPast) cs.surfaceVariant else cs.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = RenokoIcons.Calendar,
                contentDescription = null,
                tint = if (isPast) cs.onSurfaceVariant else cs.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Check-up with ${appointment.doctor}",
                style = MaterialTheme.typography.bodyLarge,
                color = if (isPast) cs.onSurfaceVariant else cs.onSurface
            )
            if (!appointment.reason.isNullOrBlank()) {
                Text(
                    text = appointment.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isPast) cs.onSurfaceVariant else cs.onSurface
                )
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        }
        IconButton(
            onClick = onRemoveClick,
            modifier = Modifier.testTag("delete_appointment_${appointment.id}")
        ) {
            Icon(
                imageVector = RenokoIcons.Close,
                contentDescription = "Remove check-up with ${appointment.doctor}",
                tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun MedicineDetailDialog(
    med: MedicineRecord,
    isCompleted: Boolean,
    completionLabel: String?,
    onToggleReminders: (Boolean) -> Unit,
    onMarkCompleted: () -> Unit,
    onRefill: (pillsLeft: Int?, durationDays: Int?) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme
    var confirmingDelete by remember { mutableStateOf(false) }
    var showRefillInput by remember { mutableStateOf(false) }
    var refillPillsText by remember { mutableStateOf("30") }
    var refillDaysText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = listOf(med.name, med.strength)
                    .filter { it.isNotBlank() && !med.name.contains(med.strength, ignoreCase = true) }
                    .ifEmpty { listOf(med.name) }
                    .joinToString(" "),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isCompleted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ext.success.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.CheckCircle,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(20.dp)
                            )
                            Column {
                                Text(
                                    text = completionLabel ?: "Prescription completed",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ext.success
                                )
                                Text(
                                    text = "You have already consumed the prescribed doses of this medicine. Reminders are turned off.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface
                                )
                            }
                        }
                    }
                }
                Text(med.scheduleSummary(), style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = "${med.form.replaceFirstChar { it.uppercase() }} · ${med.foodLabel()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
                if (!isCompleted && med.pillsLeft != null) {
                    Text(
                        text = "${med.pillsLeft} pills remaining",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (med.pillsLeft <= 10) ext.warning else cs.onSurfaceVariant
                    )
                }
                if (!med.endDate.isNullOrBlank()) {
                    Text(
                        text = if (isCompleted) "Course ended ${med.endDate}" else "Prescribed through ${med.endDate}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                if (!med.notes.isNullOrBlank()) {
                    Text(med.notes, style = MaterialTheme.typography.bodyMedium)
                }
                if (med.fromScan) {
                    Text(
                        text = "Added from a prescription scan. You checked these details.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = ext.divider)
                if (!isCompleted) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reminders", style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = med.remindersOn,
                            onCheckedChange = onToggleReminders,
                            modifier = Modifier.testTag("med_reminder_switch_${med.id}")
                        )
                    }
                    RenokoButton(
                        label = "Mark prescription completed",
                        icon = RenokoIcons.CheckCircle,
                        variant = RenokoButtonStyle.OUTLINED,
                        block = true,
                        onClick = onMarkCompleted,
                        modifier = Modifier.testTag("mark_med_completed_${med.id}")
                    )
                } else {
                    if (showRefillInput) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = refillPillsText,
                                onValueChange = { refillPillsText = it.filter(Char::isDigit) },
                                label = { Text("New pills") },
                                placeholder = { Text("30") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = refillDaysText,
                                onValueChange = { refillDaysText = it.filter(Char::isDigit) },
                                label = { Text("Days (opt)") },
                                placeholder = { Text("30") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                        RenokoButton(
                            label = "Save refill & turn reminders on",
                            icon = RenokoIcons.Refresh,
                            block = true,
                            onClick = {
                                val pills = refillPillsText.toIntOrNull()?.takeIf { it > 0 }
                                val days = refillDaysText.toIntOrNull()?.takeIf { it > 0 }
                                onRefill(pills, days)
                            },
                            modifier = Modifier.testTag("confirm_refill_med_${med.id}")
                        )
                    } else {
                        RenokoButton(
                            label = "Refill / restart prescription",
                            icon = RenokoIcons.Refresh,
                            variant = RenokoButtonStyle.OUTLINED,
                            block = true,
                            onClick = { showRefillInput = true },
                            modifier = Modifier.testTag("refill_med_${med.id}")
                        )
                    }
                }
                if (confirmingDelete) {
                    RenokoButton(
                        label = "Confirm remove",
                        variant = RenokoButtonStyle.DANGER,
                        block = true,
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_medicine_${med.id}")
                    )
                } else {
                    RenokoButton(
                        label = "Remove medicine",
                        variant = RenokoButtonStyle.TEXT,
                        tone = cs.error,
                        block = true,
                        onClick = { confirmingDelete = true }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMedicineDialog(
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        strength: String,
        form: String,
        amount: String,
        food: String,
        times: List<String>,
        pillsLeft: Int?,
        notes: String?,
        endDate: String?
    ) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var strength by remember { mutableStateOf("") }
    var form by remember { mutableStateOf("tablet") }
    var amount by remember { mutableStateOf("1 tablet") }
    var food by remember { mutableStateOf("any") }
    val selectedTimes = remember { mutableStateListOf("08:00") }
    var customTime by remember { mutableStateOf("") }
    var pillsLeftText by remember { mutableStateOf("") }
    var durationDaysText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val forms = listOf("tablet", "capsule", "liquid", "inhaler", "drops")
    val foodOptions = listOf("any" to "Any time", "with" to "With food", "without" to "Without food")
    val presetTimes = listOf("08:00", "12:00", "18:00", "21:00")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add medicine", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorText = null },
                    label = { Text("Medicine name *") },
                    placeholder = { Text("e.g. Lisinopril") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("medicine_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = strength,
                        onValueChange = { strength = it },
                        label = { Text("Strength") },
                        placeholder = { Text("10 mg") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount") },
                        placeholder = { Text("1 tablet") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Form", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    forms.forEach { option ->
                        FilterChip(
                            selected = form == option,
                            onClick = { form = option },
                            label = { Text(option.replaceFirstChar { it.uppercase() }) }
                        )
                    }
                }

                Text("Food rule", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    foodOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = food == code,
                            onClick = { food = code },
                            label = { Text(label) }
                        )
                    }
                }

                Text("Daily times", style = MaterialTheme.typography.labelLarge)
                val displayedTimes = (presetTimes + selectedTimes).distinct().sorted()
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    displayedTimes.forEach { t ->
                        val active = t in selectedTimes
                        FilterChip(
                            selected = active,
                            onClick = {
                                if (active && selectedTimes.size > 1) selectedTimes.remove(t)
                                else if (!active) selectedTimes.add(t)
                            },
                            label = { Text(t) }
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customTime,
                        onValueChange = { customTime = it; errorText = null },
                        label = { Text("Custom time (HH:mm)") },
                        placeholder = { Text("07:30") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            val trimmed = customTime.trim()
                            if (TIME_REGEX.matches(trimmed)) {
                                if (trimmed !in selectedTimes) selectedTimes.add(trimmed)
                                customTime = ""
                                errorText = null
                            } else {
                                errorText = "Use 24-hour HH:mm format, e.g. 07:30 or 19:00."
                            }
                        }
                    ) {
                        Text("Add")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = pillsLeftText,
                        onValueChange = { pillsLeftText = it.filter(Char::isDigit) },
                        label = { Text("Pills (opt)") },
                        placeholder = { Text("30") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = durationDaysText,
                        onValueChange = { durationDaysText = it.filter(Char::isDigit) },
                        label = { Text("Days (opt)") },
                        placeholder = { Text("7") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    placeholder = { Text("Take with a full glass of water") },
                    maxLines = 2,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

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
                    val trimmedName = name.trim()
                    if (trimmedName.isEmpty()) {
                        errorText = "Please enter the medicine name."
                        return@RenokoButton
                    }
                    val pendingCustom = customTime.trim()
                    if (pendingCustom.isNotEmpty()) {
                        if (TIME_REGEX.matches(pendingCustom)) {
                            if (pendingCustom !in selectedTimes) selectedTimes.add(pendingCustom)
                            customTime = ""
                        } else {
                            errorText = "Use 24-hour HH:mm format, e.g. 07:30 or 19:00."
                            return@RenokoButton
                        }
                    }
                    val validTimes = selectedTimes.filter { TIME_REGEX.matches(it) }.distinct().sorted()
                    if (validTimes.isEmpty()) {
                        errorText = "Choose at least one daily time."
                        return@RenokoButton
                    }
                    val pills = pillsLeftText.toIntOrNull()?.coerceIn(0, 10000)
                    val durationDays = durationDaysText.toIntOrNull()?.takeIf { it in 1..365 }
                    val endDate = durationDays?.let {
                        LocalDate.now().plusDays((it - 1).toLong()).toString()
                    }
                    onSave(
                        trimmedName,
                        strength.trim(),
                        form,
                        amount.trim().ifEmpty { "1 $form" },
                        food,
                        validTimes,
                        pills,
                        notes.trim().ifEmpty { null },
                        endDate
                    )
                },
                modifier = Modifier.testTag("save_medicine_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddAppointmentDialog(
    onDismiss: () -> Unit,
    onSave: (
        doctor: String,
        reason: String?,
        place: String?,
        startsAt: Date,
        reminder: String
    ) -> Unit
) {
    val context = LocalContext.current
    var doctor by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var place by remember { mutableStateOf("") }
    var daysFromNow by remember { mutableIntStateOf(1) }
    var selectedHour by remember { mutableIntStateOf(9) }
    var selectedMinute by remember { mutableIntStateOf(0) }
    var reminder by remember { mutableStateOf("1d") }
    var errorText by remember { mutableStateOf<String?>(null) }

    val dayPresets = listOf(0 to "Today", 1 to "Tomorrow", 3 to "In 3 days", 7 to "Next week", 14 to "In 2 weeks")
    val hourPresets = listOf(9 to "9:00 AM", 11 to "11:00 AM", 14 to "2:00 PM", 16 to "4:00 PM")
    val reminderOptions = listOf(
        "1d" to "1 day before",
        "1h" to "1 hour before",
        "30m" to "30 min before",
        "15m" to "15 min before",
        "none" to "Off"
    )
    val isPresetTime = selectedMinute == 0 && hourPresets.any { it.first == selectedHour }
    val formattedSelectedTime = remember(selectedHour, selectedMinute) {
        val h12 = when {
            selectedHour == 0 -> 12
            selectedHour > 12 -> selectedHour - 12
            else -> selectedHour
        }
        val amPm = if (selectedHour < 12) "AM" else "PM"
        String.format(Locale.US, "%d:%02d %s", h12, selectedMinute, amPm)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add check-up", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = doctor,
                    onValueChange = { doctor = it; errorText = null },
                    label = { Text("Doctor or clinic name *") },
                    placeholder = { Text("e.g. Dr. Elena Reyes") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("appointment_doctor_input")
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason (optional)") },
                    placeholder = { Text("Blood pressure follow-up") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = place,
                    onValueChange = { place = it },
                    label = { Text("Location (optional)") },
                    placeholder = { Text("Main Street Clinic") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Text("When", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    dayPresets.forEach { (days, label) ->
                        FilterChip(
                            selected = daysFromNow == days,
                            onClick = {
                                daysFromNow = days
                                errorText = null
                                if (days == 0) {
                                    // Default to 30 min ahead (clamped before midnight) and 15m reminder when switching to Today.
                                    val nowTime = LocalTime.now()
                                    val soon = if (nowTime.isAfter(LocalTime.of(23, 29))) {
                                        LocalTime.of(23, 59)
                                    } else {
                                        nowTime.plusMinutes(30)
                                    }
                                    selectedHour = soon.hour
                                    selectedMinute = soon.minute
                                    if (reminder == "1d") reminder = "15m"
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }

                Text("Time", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    hourPresets.forEach { (hour, label) ->
                        FilterChip(
                            selected = selectedMinute == 0 && selectedHour == hour,
                            onClick = {
                                selectedHour = hour
                                selectedMinute = 0
                                errorText = null
                            },
                            label = { Text(label) }
                        )
                    }
                    FilterChip(
                        selected = !isPresetTime,
                        onClick = {
                            runCatching {
                                TimePickerDialog(
                                    context,
                                    { _, h, m ->
                                        selectedHour = h
                                        selectedMinute = m
                                        errorText = null
                                    },
                                    selectedHour,
                                    selectedMinute,
                                    false
                                ).show()
                            }
                        },
                        label = { Text(if (isPresetTime) "Custom time" else formattedSelectedTime) },
                        modifier = Modifier.testTag("appointment_custom_time_chip")
                    )
                }

                Text("Reminder", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    reminderOptions.forEach { (code, label) ->
                        FilterChip(
                            selected = reminder == code,
                            onClick = { reminder = code },
                            label = { Text(label) }
                        )
                    }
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
                    val trimmedDoctor = doctor.trim()
                    if (trimmedDoctor.isEmpty()) {
                        errorText = "Please enter the doctor or clinic name."
                        return@RenokoButton
                    }
                    val targetDateTime = LocalDate.now()
                        .plusDays(daysFromNow.toLong())
                        .atTime(LocalTime.of(selectedHour, selectedMinute))
                        .atZone(ZoneId.systemDefault())
                        .toInstant()
                    if (targetDateTime.toEpochMilli() <= System.currentTimeMillis()) {
                        errorText = "Choose a future time so your check-up reminder can ring."
                        return@RenokoButton
                    }
                    onSave(
                        trimmedDoctor,
                        reason.trim().ifEmpty { null },
                        place.trim().ifEmpty { null },
                        Date.from(targetDateTime),
                        reminder
                    )
                },
                modifier = Modifier.testTag("save_appointment_button")
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
