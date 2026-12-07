package com.renoko.app.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.renoko.app.R
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.DoseStatus
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.data.ScheduledDose
import com.renoko.app.data.formatTimeLabel
import com.renoko.app.ui.components.AppearancePickerDialog
import com.renoko.app.ui.components.EmptyStateCard
import com.renoko.app.ui.components.MascotBannerCard
import com.renoko.app.ui.components.ProfileChip
import com.renoko.app.ui.components.RenokoBottomSheet
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoListRow
import com.renoko.app.ui.components.RenokoPlusBadge
import com.renoko.app.ui.components.SectionHeader
import com.renoko.app.ui.components.WeekSummarySheet
import com.renoko.app.ui.components.shareDoctorSummary
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.DailyGuidanceState
import com.renoko.app.viewmodel.RenokoUiState
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Exact Figma Android "today / populated" (19:3) matching src/features/today/today-screen.tsx, enhanced with live AI Health Guide. */
@Composable
fun TodayScreen(
    uiState: RenokoUiState,
    displayName: String,
    waterGlasses: Int,
    dailyGuidanceState: DailyGuidanceState,
    appearanceMode: AppearanceMode,
    onSelectAppearance: (AppearanceMode) -> Unit,
    onOpenProfile: () -> Unit,
    onOpenScanPrescription: () -> Unit,
    onTakeDose: (ScheduledDose) -> Unit,
    onSnoozeDose: (ScheduledDose) -> Unit,
    onSkipDose: (ScheduledDose) -> Unit,
    onAddWater: () -> Unit,
    onRefreshGuidance: () -> Unit,
    onEnableAiGuidance: () -> Unit,
    onAskRenokoWithPrompt: (String) -> Unit,
    onNavigateToMeds: () -> Unit,
    onNavigateToCheckups: () -> Unit,
    onNavigateToVitals: () -> Unit,
    onNavigateToAsk: () -> Unit,
    onNavigateToHelp: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current
    var appearanceOpen by remember { mutableStateOf(false) }
    var showWeekSummary by remember { mutableStateOf(false) }
    var openReminderDose by remember { mutableStateOf<ScheduledDose?>(null) }

    val todayLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, MMMM d"))
    val greeting = when (LocalTime.now().hour) {
        in 5..11 -> strings.goodMorning
        in 12..17 -> strings.goodAfternoon
        else -> strings.goodEvening
    }
    val greetingTitle = if (displayName.isNotBlank()) "$greeting, $displayName" else greeting

    val doses = uiState.todaySchedule
    val nextDose = doses.firstOrNull { it.status == DoseStatus.NEXT || it.status == DoseStatus.MISSED }
    val takenCount = doses.count { it.status == DoseStatus.TAKEN }
    val greetingSubtitle = when {
        uiState.medicines.isEmpty() -> "Add your first medicine and Renoko will keep your day on track."
        doses.isEmpty() -> "No medicines are scheduled for today."
        takenCount == doses.size -> "All done for today. Nice work."
        else -> "$takenCount of ${doses.size} doses taken today."
    }

    val latestBp = uiState.vitals.firstOrNull { it.type == "blood-pressure" }
    val nextCheckup = uiState.appointments.firstOrNull {
        (it.startsAt?.toDate()?.time ?: 0L) >= System.currentTimeMillis()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 17.dp, vertical = 0.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Android Material 3 small top app bar (64dp) + ProfileChip / date row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 64.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.tabToday,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    IconButton(
                        onClick = { appearanceOpen = true },
                        modifier = Modifier.testTag("appearance_toggle_button")
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Sun,
                            contentDescription = "Appearance: ${appearanceMode.label}",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ProfileChip(
                        name = displayName.ifBlank { "You" },
                        initial = displayName.firstOrNull()?.uppercase() ?: "R",
                        onClick = onOpenProfile
                    )
                    Text(
                        text = todayLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            MascotBannerCard(
                mascotRes = R.drawable.mascot_today,
                title = greetingTitle,
                subtitle = greetingSubtitle
            )
        }

        if (nextDose != null) {
            item {
                NextDoseHeroCard(
                    dose = nextDose,
                    onTaken = { onTakeDose(nextDose) },
                    onSnooze = { onSnoozeDose(nextDose) },
                    onSkip = { onSkipDose(nextDose) }
                )
            }
        }

        item {
            RenokoHealthGuideCard(
                state = dailyGuidanceState,
                onRefresh = onRefreshGuidance,
                onEnableAi = onEnableAiGuidance,
                onAction = { target, askPrompt ->
                    when (target) {
                        "meds" -> onNavigateToMeds()
                        "scan" -> onOpenScanPrescription()
                        "checkups" -> onNavigateToCheckups()
                        "vitals" -> onNavigateToVitals()
                        "water" -> onAddWater()
                        "help" -> onNavigateToHelp()
                        else -> onAskRenokoWithPrompt(askPrompt)
                    }
                },
                onAskAbout = onAskRenokoWithPrompt,
                onOpenAsk = onNavigateToAsk
            )
        }

        item {
            SectionHeader(strings.todaysSchedule)
        }

        item {
            if (doses.isNotEmpty()) {
                RenokoCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Image(
                            painter = painterResource(R.drawable.mascot_reminder),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(width = 72.dp, height = 84.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$takenCount of ${doses.size} taken",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (takenCount == doses.size) "Everything for today is done."
                                else "Tap an open dose when you take it.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = ext.divider)
                    doses.forEachIndexed { idx, dose ->
                        ExpoDoseRow(
                            dose = dose,
                            onTakeNow = { onTakeDose(dose) },
                            onOpenReminder = if (dose.status == DoseStatus.NEXT) {
                                { openReminderDose = dose }
                            } else null
                        )
                        if (idx < doses.lastIndex) {
                            HorizontalDivider(color = ext.divider)
                        }
                    }
                }
            } else if (uiState.medicines.isEmpty()) {
                EmptyStateCard(
                    mascotRes = R.drawable.mascot_no_medicine,
                    title = "No medicines yet",
                    description = "Add your first medicine and Renoko will remind you when it is time to take it."
                ) {
                    RenokoButton(
                        label = "Scan prescription",
                        icon = RenokoIcons.Scan,
                        block = true,
                        onClick = onOpenScanPrescription,
                        modifier = Modifier.testTag("today_add_medicine_button")
                    )
                }
            } else {
                EmptyStateCard(
                    mascotRes = R.drawable.mascot_default,
                    title = "Nothing due today",
                    description = "None of your medicines are scheduled for today."
                )
            }
        }

        item {
            SectionHeader("Quick log")
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ExpoQuickLogTile(
                    icon = RenokoIcons.Drop,
                    label = "Water",
                    value = "$waterGlasses of 8 glasses",
                    note = "Not saved yet",
                    emphasized = waterGlasses > 0,
                    actionLabel = "+1 glass",
                    onAction = onAddWater,
                    testTag = "quick_log_water_button",
                    modifier = Modifier.weight(1f)
                )
                ExpoQuickLogTile(
                    icon = RenokoIcons.Heart,
                    label = "Blood pressure",
                    value = latestBp?.displayValue() ?: "Not logged yet",
                    emphasized = latestBp != null,
                    actionLabel = "Log now",
                    onAction = onNavigateToVitals,
                    testTag = "quick_log_bp_button",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            SectionHeader("Coming up")
        }

        item {
            Column {
                RenokoListRow(
                    icon = RenokoIcons.Calendar,
                    title = if (nextCheckup != null) "Check-up with ${nextCheckup.doctor}" else "No check-ups yet",
                    subtitle = if (nextCheckup?.startsAt != null) {
                        SimpleDateFormat("EEE, MMM d · h:mm a", Locale.getDefault()).format(nextCheckup.startsAt.toDate())
                    } else {
                        "Add your next doctor visit"
                    },
                    onClick = onNavigateToCheckups
                )
                if (uiState.medicines.isNotEmpty()) {
                    RenokoListRow(
                        icon = RenokoIcons.ChartBars,
                        title = "Your week",
                        subtitle = if (doses.isNotEmpty()) "$takenCount of ${doses.size} doses taken today" else "See your 7-day progress",
                        onClick = { showWeekSummary = true }
                    )
                }
            }
        }

        // Bottom Ask Renoko Plus card (Figma today-screen.tsx lines 174-186)
        item {
            Spacer(Modifier.height(8.dp))
            RenokoCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RenokoPlusBadge()
                    Text(
                        text = "Ask Renoko how you feel",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Renoko Plus checks symptoms and explains prescriptions. Emergency tools stay free in Help.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    RenokoButton(
                        label = "See what Renoko can do",
                        variant = RenokoButtonStyle.OUTLINED,
                        onClick = onNavigateToAsk,
                        modifier = Modifier.testTag("today_open_ask_button")
                    )
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (appearanceOpen) {
        AppearancePickerDialog(
            selectedMode = appearanceMode,
            onPick = onSelectAppearance,
            onDismiss = { appearanceOpen = false }
        )
    }

    if (showWeekSummary) {
        WeekSummarySheet(
            uiState = uiState,
            onShare = { shareDoctorSummary(context, uiState) },
            onDismiss = { showWeekSummary = false }
        )
    }

    openReminderDose?.let { dose ->
        RenokoBottomSheet(
            title = dose.medicineName,
            onDismiss = { openReminderDose = null }
        ) {
            Text(
                text = "Scheduled at ${formatTimeLabel(dose.time)} · ${dose.amount} · ${dose.foodRule}",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RenokoButton(
                label = "Mark as taken",
                block = true,
                onClick = {
                    onTakeDose(dose)
                    openReminderDose = null
                }
            )
            RenokoButton(
                label = "Snooze 10 min",
                variant = RenokoButtonStyle.OUTLINED,
                block = true,
                onClick = {
                    onSnoozeDose(dose)
                    openReminderDose = null
                }
            )
            RenokoButton(
                label = "Skip this dose",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = {
                    onSkipDose(dose)
                    openReminderDose = null
                }
            )
        }
    }
}

/** Figma "Cards and banners/Hero card" on Today: primaryContainer fill, 16dp radius, pill actions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NextDoseHeroCard(
    dose: ScheduledDose,
    onTaken: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cs.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = if (dose.status == DoseStatus.MISSED) {
                        "Overdue dose · ${formatTimeLabel(dose.time)}"
                    } else {
                        "Next dose at ${formatTimeLabel(dose.time)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.onPrimaryContainer
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = dose.medicineName,
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onPrimaryContainer
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${dose.amount} · ${dose.foodRule}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = cs.onPrimaryContainer
                )
            }

            if (!dose.snoozedUntilLabel.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = RenokoIcons.Bell,
                        contentDescription = null,
                        tint = cs.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Snoozed. We will remind you again at ${dose.snoozedUntilLabel}.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onPrimaryContainer
                    )
                }
            }

            RenokoButton(
                label = "Mark as taken",
                variant = RenokoButtonStyle.PRIMARY,
                block = true,
                onClick = onTaken,
                modifier = Modifier.testTag("next_dose_take_button")
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RenokoButton(
                    label = "Snooze 10 min",
                    variant = RenokoButtonStyle.OUTLINED,
                    tone = cs.onPrimaryContainer,
                    onClick = onSnooze,
                    modifier = Modifier.testTag("next_dose_snooze_button")
                )
                RenokoButton(
                    label = "Skip this dose",
                    variant = RenokoButtonStyle.TEXT,
                    tone = cs.onPrimaryContainer,
                    onClick = onSkip,
                    modifier = Modifier.testTag("next_dose_skip_button")
                )
            }
        }
    }
}

/** Exact Figma "Dose row" (dose-row.tsx): Take now pill ONLY for missed; Next opens reminder; Taken/Upcoming clean. */
@Composable
private fun ExpoDoseRow(
    dose: ScheduledDose,
    onTakeNow: () -> Unit,
    onOpenReminder: (() -> Unit)?
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme
    val (label, icon, color) = when (dose.status) {
        DoseStatus.TAKEN -> Triple("Taken", RenokoIcons.Check, ext.success)
        DoseStatus.MISSED -> Triple("Missed", RenokoIcons.Alert, cs.error)
        DoseStatus.SKIPPED -> Triple("Skipped", RenokoIcons.Clock, cs.onSurfaceVariant)
        DoseStatus.NEXT -> Triple("Next", RenokoIcons.Clock, cs.onSurfaceVariant)
        DoseStatus.UPCOMING -> Triple("Upcoming", RenokoIcons.Clock, cs.onSurfaceVariant)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onOpenReminder != null) Modifier.clickable(onClick = onOpenReminder) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = dose.medicineName,
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurface
            )
            Text(
                text = "${formatTimeLabel(dose.time)} · ${dose.amount}",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = color)
                if (onOpenReminder != null) {
                    Icon(
                        imageVector = RenokoIcons.ChevronRight,
                        contentDescription = null,
                        tint = cs.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            if (dose.status == DoseStatus.MISSED) {
                RenokoButton(
                    label = "Take now",
                    variant = RenokoButtonStyle.OUTLINED,
                    onClick = onTakeNow,
                    modifier = Modifier.testTag("take_dose_${dose.id}")
                )
            }
        }
    }
}

/** Figma "Cards and banners/Quick log tile": RenokoCard, 170dp min height, 22dp icon, outlined pill CTA. */
@Composable
private fun ExpoQuickLogTile(
    icon: ImageVector,
    label: String,
    value: String,
    actionLabel: String,
    onAction: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    note: String? = null
) {
    RenokoCard(modifier = modifier.defaultMinSize(minHeight = 170.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 170.dp)
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = value,
                    style = if (emphasized) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!note.isNullOrBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            RenokoButton(
                label = actionLabel,
                variant = RenokoButtonStyle.OUTLINED,
                block = true,
                onClick = onAction,
                modifier = Modifier.testTag(testTag)
            )
        }
    }
}

/** Live consent-gated AI health companion card on Today that guides the user across their routines & app features. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenokoHealthGuideCard(
    state: DailyGuidanceState,
    onRefresh: () -> Unit,
    onEnableAi: () -> Unit,
    onAction: (actionTarget: String, askPrompt: String) -> Unit,
    onAskAbout: (prompt: String) -> Unit,
    onOpenAsk: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    RenokoCard(modifier = Modifier.testTag("today_health_guide_card")) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.mascot_avatar),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = "Renoko health guide",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary
                    )
                }
                if (state is DailyGuidanceState.Ready || state is DailyGuidanceState.Error) {
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("today_guidance_refresh_button")
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Refresh,
                            contentDescription = "Refresh health tip",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            when (state) {
                is DailyGuidanceState.ConsentRequired -> {
                    Text(
                        text = "Get gentle daily guidance",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface
                    )
                    Text(
                        text = "Turn on AI help to receive plain-language tips based on your saved medicines, vitals, and check-ups. Your name and email stay private.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RenokoButton(
                            label = "Turn on AI guidance",
                            icon = RenokoIcons.Sparkle,
                            variant = RenokoButtonStyle.OUTLINED,
                            onClick = onEnableAi,
                            modifier = Modifier.testTag("today_enable_ai_guidance_button")
                        )
                        RenokoButton(
                            label = "Open Ask",
                            variant = RenokoButtonStyle.TEXT,
                            onClick = onOpenAsk,
                            modifier = Modifier.testTag("today_guidance_open_ask_button")
                        )
                    }
                }

                is DailyGuidanceState.Loading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 6.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = cs.primary
                        )
                        Text(
                            text = "Preparing your personalized health tip…",
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                is DailyGuidanceState.Ready -> {
                    val guidance = state.guidance
                    Text(
                        text = guidance.headline,
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurface
                    )
                    Text(
                        text = guidance.tip,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        RenokoButton(
                            label = guidance.actionLabel,
                            variant = RenokoButtonStyle.OUTLINED,
                            onClick = { onAction(guidance.actionTarget, guidance.askPrompt) },
                            modifier = Modifier.testTag("today_guidance_action_button")
                        )
                        if (guidance.actionTarget != "ask") {
                            RenokoButton(
                                label = "Ask Renoko about this",
                                variant = RenokoButtonStyle.TEXT,
                                onClick = { onAskAbout(guidance.askPrompt) },
                                modifier = Modifier.testTag("today_guidance_ask_button")
                            )
                        }
                    }
                }

                is DailyGuidanceState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )
                    RenokoButton(
                        label = "Try again",
                        variant = RenokoButtonStyle.OUTLINED,
                        onClick = onRefresh,
                        modifier = Modifier.testTag("today_guidance_retry_button")
                    )
                }
            }
        }
    }
}
