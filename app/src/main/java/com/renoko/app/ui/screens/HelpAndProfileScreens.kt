package com.renoko.app.ui.screens

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.renoko.app.BuildConfig
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.AppUpdateChecker
import com.renoko.app.data.AppUpdateUiState
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.EmergencyDirectory
import com.renoko.app.data.EmergencyInfo
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.data.ProfileDetailsHelper
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.components.AppUpdateSheet
import com.renoko.app.ui.components.AppearancePickerDialog
import com.renoko.app.ui.components.BirthdayAgeAndSexFields
import com.renoko.app.ui.components.ConnectedDevicesSheet
import com.renoko.app.ui.components.EmergencyCard
import com.renoko.app.ui.components.LanguagePickerSheet
import com.renoko.app.ui.components.LegalDocumentSheet
import com.renoko.app.ui.components.LegalDocumentType
import com.renoko.app.ui.components.RegionPickerDialog
import com.renoko.app.ui.components.RenokoBottomSheet
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoListRow
import com.renoko.app.ui.components.RenokoTag
import com.renoko.app.ui.components.RenokoTextField
import com.renoko.app.ui.components.SectionHeader
import com.renoko.app.ui.components.appUpdateSummarySubtitle
import com.renoko.app.ui.components.hasClinicLocationPermission
import com.renoko.app.ui.components.hasFineLocationPermission
import com.renoko.app.ui.components.isDeviceLocationEnabled
import com.renoko.app.ui.components.openAppLocationSettings
import com.renoko.app.ui.components.openClinicsInMaps
import com.renoko.app.ui.components.openLocationSettings
import com.renoko.app.ui.components.resolveCurrentDeviceLocation
import com.renoko.app.data.BleMeasurementType
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.ui.components.smartwatchSummarySubtitle
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.RenokoUiState
import com.renoko.app.viewmodel.SmartwatchSyncUiState
import kotlinx.coroutines.launch

private data class FirstAidGuide(
    val id: String,
    val title: String,
    val steps: List<String>
)

private val OFFLINE_FIRST_AID_GUIDES = listOf(
    FirstAidGuide(
        id = "cpr",
        title = "CPR for an adult",
        steps = listOf(
            "Call emergency services immediately and put your phone on speaker.",
            "Lay the person flat on their back on a firm surface.",
            "Place the heel of one hand in the center of the chest, stack your other hand on top, and interlock fingers.",
            "Push hard and fast: about 2 inches deep at 100 to 120 pushes per minute.",
            "Keep going without stopping until emergency responders take over or an AED arrives."
        )
    ),
    FirstAidGuide(
        id = "choking",
        title = "Choking",
        steps = listOf(
            "Ask 'Are you choking?' If they cannot speak or cough forcefully, call emergency services.",
            "Stand behind them, lean them slightly forward, and give 5 firm back blows between the shoulder blades.",
            "Wrap your arms around their waist, place a fist just above the navel, and give 5 quick inward-and-upward thrusts.",
            "Alternate 5 back blows and 5 abdominal thrusts until the object clears or they become unresponsive (begin CPR)."
        )
    ),
    FirstAidGuide(
        id = "bleeding",
        title = "Heavy bleeding",
        steps = listOf(
            "Call emergency services right away.",
            "Press firmly and directly on the wound with a clean cloth, gauze, or your hands.",
            "Do not remove a soaked cloth — place another cloth on top and keep pressing steadily.",
            "Keep the injured person lying down and warm until help arrives."
        )
    ),
    FirstAidGuide(
        id = "burns",
        title = "Burns",
        steps = listOf(
            "Hold the burned skin under cool (not icy) running water for 10 to 20 minutes.",
            "Gently remove rings, watches, or tight clothing near the burn before swelling starts.",
            "Cover loosely with a clean, non-stick bandage or plastic wrap. Do not apply butter, oil, or toothpaste.",
            "Call emergency services for large, deep, or airway/face/hand burns."
        )
    ),
    FirstAidGuide(
        id = "allergy",
        title = "Allergic reaction",
        steps = listOf(
            "If the person has an epinephrine auto-injector (EpiPen), use it immediately on the outer thigh.",
            "Call emergency services right away, even if symptoms start to improve.",
            "Help them lie flat with legs slightly raised — or sit upright if breathing is easier that way.",
            "Stay with them and be ready to give a second dose after 5 to 15 minutes if symptoms return."
        )
    )
)

private val RED_FLAGS = listOf(
    "Chest pain or pressure",
    "Trouble breathing",
    "Face drooping, arm weakness, or slurred speech",
    "Heavy bleeding that will not stop",
    "Seizure, fainting, or sudden confusion",
    "Thoughts of ending your life (also call a crisis line)"
)

/** Exact Figma "help / default" (20:120) matching src/features/help/help-screen.tsx. Works offline and without sign-in. */
@Composable
fun HelpScreen(
    emergencyNumber: String,
    regionName: String,
    regionCode: String,
    customNumberActive: Boolean,
    emergencyInfo: EmergencyInfo?,
    onRegionChanged: (String) -> Unit,
    onCustomNumberChanged: (String?) -> Unit = {},
    showBackButton: Boolean = false,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    val scope = rememberCoroutineScope()
    var expandedGuideId by remember { mutableStateOf<String?>(null) }
    var isLocatingClinics by remember { mutableStateOf(false) }
    var locationIssueKind by remember { mutableStateOf<String?>(null) } // "permission", "gps_off", "no_fix"
    var askedPreciseThisSession by remember { mutableStateOf(false) }

    fun launchClinicsWithLocation() {
        if (isLocatingClinics) return
        if (!hasClinicLocationPermission(context)) {
            locationIssueKind = "permission"
            return
        }
        if (!isDeviceLocationEnabled(context)) {
            locationIssueKind = "gps_off"
            return
        }
        locationIssueKind = null
        isLocatingClinics = true
        scope.launch {
            try {
                val loc = resolveCurrentDeviceLocation(context)
                if (loc != null) {
                    locationIssueKind = null
                    openClinicsInMaps(
                        context = context,
                        latitude = loc.latitude,
                        longitude = loc.longitude,
                        regionName = regionName
                    )
                } else {
                    locationIssueKind = "no_fix"
                }
            } finally {
                isLocatingClinics = false
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        askedPreciseThisSession = true
        launchClinicsWithLocation()
    }

    if (showBackButton) {
        BackHandler(onBack = onBack)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .then(if (showBackButton) Modifier.safeDrawingPadding() else Modifier),
        contentPadding = PaddingValues(horizontal = 17.dp, vertical = 0.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showBackButton) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("help_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
                Text(
                    text = "Help",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        item {
            EmergencyCard(
                emergencyNumber = emergencyNumber,
                regionName = regionName,
                regionCode = regionCode,
                customNumberActive = customNumberActive,
                onRegionChanged = onRegionChanged,
                onCustomNumberChanged = onCustomNumberChanged
            )
        }

        val hasMedicalId = emergencyInfo != null && (
            !emergencyInfo.bloodType.isNullOrBlank() ||
                !emergencyInfo.allergies.isNullOrBlank() ||
                !emergencyInfo.conditions.isNullOrBlank()
            )
        if (hasMedicalId && emergencyInfo != null) {
            item {
                RenokoCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.Shield,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text("My Medical ID", style = MaterialTheme.typography.titleLarge)
                        }
                        if (!emergencyInfo.bloodType.isNullOrBlank()) {
                            Text("Blood type: ${emergencyInfo.bloodType}", style = MaterialTheme.typography.bodyLarge)
                        }
                        if (!emergencyInfo.allergies.isNullOrBlank()) {
                            Text("Allergies: ${emergencyInfo.allergies}", style = MaterialTheme.typography.bodyLarge)
                        }
                        if (!emergencyInfo.conditions.isNullOrBlank()) {
                            Text("Conditions: ${emergencyInfo.conditions}", style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        }

        item {
            RenokoCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Call now if you have",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    RED_FLAGS.forEach { flag ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.Alert,
                                contentDescription = null,
                                tint = ext.critical,
                                modifier = Modifier
                                    .padding(top = 3.dp)
                                    .size(20.dp)
                            )
                            Text(
                                text = flag,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Text(
                        text = "Not sure? Call anyway. Renoko gives general guidance, not a diagnosis.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }

        item {
            SectionHeader("Find care")
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RenokoListRow(
                    icon = RenokoIcons.Clinic,
                    title = "Clinics near me",
                    subtitle = if (isLocatingClinics) {
                        "Getting your exact location…"
                    } else {
                        "Uses your current GPS location in Google Maps"
                    },
                    onClick = {
                        if (isLocatingClinics) return@RenokoListRow
                        val hasAny = hasClinicLocationPermission(context)
                        val hasFine = hasFineLocationPermission(context)
                        if (hasFine || (hasAny && askedPreciseThisSession)) {
                            launchClinicsWithLocation()
                        } else {
                            locationPermissionLauncher.launch(
                                arrayOf(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                                )
                            )
                        }
                    },
                    modifier = Modifier.testTag("clinics_near_me_card")
                )

                val issue = locationIssueKind
                if (issue != null) {
                    val issueText = when (issue) {
                        "gps_off" -> "Phone Location (GPS) is turned off. Turn on Location so Google Maps opens in your current area."
                        "permission" -> "Location permission is off. Allow Precise location for Renoko so Maps searches your exact city."
                        else -> "Could not get a fresh GPS fix right now. Make sure Location is on and try again, or open Maps directly."
                    }
                    RenokoCard {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = issueText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                RenokoButton(
                                    label = when (issue) {
                                        "gps_off" -> "Turn on Location"
                                        "permission" -> "Open settings"
                                        else -> "Try again"
                                    },
                                    onClick = {
                                        when (issue) {
                                            "gps_off" -> openLocationSettings(context)
                                            "permission" -> openAppLocationSettings(context)
                                            else -> launchClinicsWithLocation()
                                        }
                                    },
                                    variant = RenokoButtonStyle.PRIMARY,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clinics_location_fix_button")
                                )
                                RenokoButton(
                                    label = "Open Maps",
                                    onClick = {
                                        locationIssueKind = null
                                        openClinicsInMaps(
                                            context = context,
                                            latitude = null,
                                            longitude = null,
                                            regionName = regionName
                                        )
                                    },
                                    variant = RenokoButtonStyle.OUTLINED,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("clinics_open_maps_anyway_button")
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "First-aid guides",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                RenokoTag("Works offline")
            }
        }

        item {
            RenokoCard {
                OFFLINE_FIRST_AID_GUIDES.forEachIndexed { idx, guide ->
                    val expanded = expandedGuideId == guide.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .clickable { expandedGuideId = if (expanded) null else guide.id }
                            .padding(horizontal = 16.dp, vertical = 18.dp)
                            .testTag("first_aid_${guide.id}"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = guide.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Icon(
                                imageVector = if (expanded) RenokoIcons.ChevronDown else RenokoIcons.ChevronRight,
                                contentDescription = if (expanded) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (expanded) {
                            guide.steps.forEachIndexed { stepIdx, step ->
                                Text(
                                    text = "${stepIdx + 1}. $step",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (idx < OFFLINE_FIRST_AID_GUIDES.lastIndex) {
                        HorizontalDivider(color = ext.divider)
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

/** Exact Figma "profile / hub" (22:273) matching src/features/profile/profile-screen.tsx. */
@Composable
fun ProfileScreen(
    uiState: RenokoUiState,
    email: String?,
    appearanceMode: AppearanceMode,
    selectedLanguage: AppLanguage = AppLanguage.EN,
    currentRegion: String,
    customEmergencyNumber: String?,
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
    updateState: AppUpdateUiState = AppUpdateUiState.Idle,
    configuredUpdateRepo: String = "",
    onCheckForUpdates: () -> Unit = {},
    onSaveCustomUpdateRepo: (String) -> Boolean = { false },
    getCustomNumberForRegion: (String) -> String? = { null },
    onBack: () -> Unit,
    onChangeAppearance: (AppearanceMode) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onOpenRenokoPlus: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onSaveProfile: (
        firstName: String,
        region: String,
        customEmergency: String?,
        birthDate: String?,
        updateBirthDate: Boolean,
        sex: String?,
        updateSex: Boolean,
        aiConsent: Boolean,
        emergencyInfo: EmergencyInfo
    ) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current
    val profile = uiState.profile
    val currentName = profile?.firstName?.takeIf { it.isNotBlank() } ?: "Your profile"
    val initial = (profile?.firstName?.firstOrNull() ?: email?.firstOrNull() ?: 'R').uppercase()
    val regionName = EmergencyDirectory.regionNameFor(currentRegion)
    val activeEmergencyNumber = customEmergencyNumber?.takeIf { it.isNotBlank() }
        ?: EmergencyDirectory.emergencyNumberFor(currentRegion)
    val age = ProfileDetailsHelper.calculateAge(profile?.birthDate)
    val sexLabel = ProfileDetailsHelper.sexLabel(profile?.sex)
    val detailsLine = listOfNotNull(
        age?.let { "$it years old" },
        sexLabel
    ).joinToString(" · ")
    val aiOn = profile?.aiConsent == true

    var showEditDetails by remember { mutableStateOf(false) }
    var showEditEmergency by remember { mutableStateOf(false) }
    var showConnectedDevices by remember { mutableStateOf(false) }
    var showAppUpdates by remember { mutableStateOf(false) }
    var showAppearance by remember { mutableStateOf(false) }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showConfirmSignOut by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    var infoSheetTitleAndBody by remember { mutableStateOf<Pair<String, String>?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background),
        contentPadding = PaddingValues(horizontal = 17.dp, vertical = 0.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("profile_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = strings.profileTitle,
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onBackground
                )
            }
        }

        // Profile summary card
        item {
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
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(cs.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onPrimaryContainer
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = currentName,
                            style = MaterialTheme.typography.titleLarge,
                            color = cs.onSurface
                        )
                        Text(
                            text = email ?: regionName,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                        if (detailsLine.isNotEmpty()) {
                            Text(
                                text = detailsLine,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    RenokoButton(
                        label = "Edit",
                        variant = RenokoButtonStyle.OUTLINED,
                        onClick = { showEditDetails = true },
                        modifier = Modifier.testTag("edit_profile_button")
                    )
                }
            }
        }

        // Figma "You are on the Free plan" primaryContainer card
        item {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = cs.primaryContainer
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "You are on the Free plan",
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onPrimaryContainer
                    )
                    Text(
                        text = "2 reminders. Plus adds unlimited reminders, prescription scanning, and AI chat.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onPrimaryContainer
                    )
                    RenokoButton(
                        label = "See Renoko Plus",
                        block = true,
                        onClick = onOpenRenokoPlus,
                        modifier = Modifier.testTag("see_renoko_plus_button")
                    )
                    Text(
                        text = "Emergency help is always free.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onPrimaryContainer
                    )
                }
            }
        }

        item { SectionHeader("Care") }

        item {
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.People,
                    title = "People",
                    subtitle = "Just you",
                    onClick = {
                        infoSheetTitleAndBody = "People" to
                            "Currently managing your own health profile ($currentName). Caregiver and family profile sharing will be available in a future update."
                    }
                )
                RenokoListRow(
                    icon = RenokoIcons.Phone,
                    title = "Emergency",
                    subtitle = if (!customEmergencyNumber.isNullOrBlank()) {
                        "Custom number $activeEmergencyNumber · Medical info"
                    } else {
                        "Number $activeEmergencyNumber · Medical info"
                    },
                    onClick = { showEditEmergency = true },
                    modifier = Modifier.testTag("profile_emergency_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.Watch,
                    title = "Connected devices",
                    subtitle = smartwatchSummarySubtitle(smartwatchState, bleWatchState),
                    showDivider = false,
                    onClick = { showConnectedDevices = true },
                    modifier = Modifier.testTag("profile_connected_devices_row")
                )
            }
        }

        item { SectionHeader("Alerts") }

        item {
            val remindersEnabled = RenokoReminderScheduler.hasNotificationPermission(context)
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.Bell,
                    title = "Notifications",
                    subtitle = if (remindersEnabled) {
                        "On · Reminders, lock screen, snooze"
                    } else {
                        "Off · Tap to turn on reminders"
                    },
                    showDivider = false,
                    onClick = onOpenNotifications,
                    modifier = Modifier.testTag("profile_notifications_row")
                )
            }
        }

        item { SectionHeader("Privacy") }

        item {
            RenokoCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Let AI features help me",
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Sends de-identified health summaries to AI when you ask a question.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = aiOn,
                        onCheckedChange = { checked ->
                            onSaveProfile(
                                profile?.firstName.orEmpty(),
                                currentRegion,
                                customEmergencyNumber,
                                profile?.birthDate,
                                false,
                                profile?.sex,
                                false,
                                checked,
                                profile?.emergency ?: EmergencyInfo()
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = cs.primary,
                            checkedThumbColor = cs.surface,
                            uncheckedTrackColor = cs.outline.copy(alpha = 0.35f),
                            uncheckedThumbColor = cs.surface
                        ),
                        modifier = Modifier.testTag("profile_ai_consent_switch")
                    )
                }
                HorizontalDivider(color = ext.divider)
                RenokoListRow(
                    icon = RenokoIcons.Lock,
                    title = "Privacy and data",
                    subtitle = "AI, photos, your data, delete account",
                    showDivider = false,
                    onClick = {
                        infoSheetTitleAndBody = "Privacy and data" to
                            "Your medicines, doses, vitals, and check-ups are stored privately under your account. Your name and email are never sent to AI models."
                    }
                )
            }
        }

        item { SectionHeader("App") }

        item {
            RenokoCard {
                val regionAndDetailsSubtitle = buildString {
                    append(regionName)
                    append(" · ")
                    append(activeEmergencyNumber)
                    if (detailsLine.isNotEmpty()) {
                        append(" · ")
                        append(detailsLine)
                    }
                }
                RenokoListRow(
                    icon = RenokoIcons.Globe,
                    title = strings.languageLabel,
                    subtitle = if (selectedLanguage.nativeName == selectedLanguage.englishName) {
                        "${selectedLanguage.nativeName} · ${selectedLanguage.countries}"
                    } else {
                        "${selectedLanguage.nativeName} (${selectedLanguage.englishName})"
                    },
                    onClick = { showLanguagePicker = true },
                    modifier = Modifier.testTag("profile_language_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.MapPin,
                    title = strings.regionAndDetails,
                    subtitle = regionAndDetailsSubtitle,
                    onClick = { showEditDetails = true },
                    modifier = Modifier.testTag("profile_region_details_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.Moon,
                    title = strings.appearance,
                    subtitle = if (appearanceMode == AppearanceMode.SYSTEM) "Same as phone" else appearanceMode.label,
                    showDivider = false,
                    onClick = { showAppearance = true }
                )
            }
        }

        item { SectionHeader("Help") }

        item {
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.Lifebuoy,
                    title = "Help and support",
                    onClick = {
                        infoSheetTitleAndBody = "Help and support" to
                            "For urgent medical issues, use the red Emergency button in the Help tab to call local emergency services immediately."
                    }
                )
                RenokoListRow(
                    icon = RenokoIcons.Shield,
                    title = "Terms of Use",
                    onClick = { activeLegalDoc = LegalDocumentType.TERMS },
                    modifier = Modifier.testTag("profile_terms_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.Lock,
                    title = "Privacy Policy",
                    onClick = { activeLegalDoc = LegalDocumentType.PRIVACY },
                    modifier = Modifier.testTag("profile_privacy_policy_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.CheckCircle,
                    title = "Review welcome setup",
                    subtitle = "Consent, personal details, and completion",
                    onClick = onReplayOnboarding,
                    modifier = Modifier.testTag("profile_replay_onboarding_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.Download,
                    title = "App updates",
                    subtitle = appUpdateSummarySubtitle(updateState),
                    onClick = { showAppUpdates = true },
                    modifier = Modifier.testTag("profile_app_updates_row")
                )
                RenokoListRow(
                    icon = RenokoIcons.Info,
                    title = "About Renoko",
                    subtitle = "Version ${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})",
                    showDivider = false,
                    onClick = {
                        infoSheetTitleAndBody = "About Renoko" to
                            "Renoko v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) — your calm health companion for medicine reminders, vitals tracking, offline first-aid, and safe AI health guidance."
                    }
                )
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            RenokoButton(
                label = strings.signOut,
                variant = RenokoButtonStyle.OUTLINED,
                icon = RenokoIcons.SignOut,
                block = true,
                onClick = { showConfirmSignOut = true },
                modifier = Modifier.testTag("sign_out_button")
            )
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    if (showAppUpdates) {
        AppUpdateSheet(
            state = updateState,
            configuredRepo = configuredUpdateRepo,
            onCheckNow = onCheckForUpdates,
            onDownload = { url -> AppUpdateChecker.openUpdateUrl(context, url) },
            onOpenReleasePage = { url -> AppUpdateChecker.openUpdateUrl(context, url) },
            onSaveCustomRepo = onSaveCustomUpdateRepo,
            onDismiss = { showAppUpdates = false }
        )
    }

    if (showConnectedDevices) {
        ConnectedDevicesSheet(
            state = smartwatchState,
            onRefreshStatus = onRefreshSmartwatchStatus,
            onPermissionsResult = onSmartwatchPermissionsResult,
            onSyncNow = onSyncSmartwatchVitals,
            onDismiss = { showConnectedDevices = false },
            bleState = bleWatchState,
            onRefreshBleStatus = onRefreshBleStatus,
            onStartBleScan = onStartBleScan,
            onStopBleScan = onStopBleScan,
            onConnectBleWatch = onConnectBleWatch,
            onDisconnectBleWatch = onDisconnectBleWatch,
            onSaveLiveBleHeartRate = onSaveLiveBleHeartRate,
            onTriggerBleMeasurement = onTriggerBleMeasurement,
            onStopBleMeasurement = onStopBleMeasurement
        )
    }

    if (showLanguagePicker) {
        LanguagePickerSheet(
            selectedLanguage = selectedLanguage,
            onSelect = onChangeLanguage,
            onDismiss = { showLanguagePicker = false }
        )
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            documentType = doc,
            onDismiss = { activeLegalDoc = null }
        )
    }

    infoSheetTitleAndBody?.let { (title, body) ->
        RenokoBottomSheet(
            title = title,
            onDismiss = { infoSheetTitleAndBody = null }
        ) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (title == "Privacy and data") {
                RenokoButton(
                    label = "Read Terms of Use",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        infoSheetTitleAndBody = null
                        activeLegalDoc = LegalDocumentType.TERMS
                    }
                )
                RenokoButton(
                    label = "Read Privacy Policy",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        infoSheetTitleAndBody = null
                        activeLegalDoc = LegalDocumentType.PRIVACY
                    }
                )
            }
            RenokoButton(
                label = "Close",
                block = true,
                onClick = { infoSheetTitleAndBody = null }
            )
        }
    }

    if (showEditDetails) {
        EditProfileDetailsSheet(
            initialFirstName = profile?.firstName.orEmpty(),
            initialBirthDate = profile?.birthDate,
            initialSex = profile?.sex,
            initialRegion = currentRegion,
            initialCustomEmergency = customEmergencyNumber,
            getCustomNumberForRegion = getCustomNumberForRegion,
            onDismiss = { showEditDetails = false },
            onSave = { name, birthDate, sex, region, customNum ->
                onSaveProfile(
                    name,
                    region,
                    customNum,
                    birthDate,
                    true,
                    sex,
                    true,
                    aiOn,
                    profile?.emergency ?: EmergencyInfo()
                )
                showEditDetails = false
            }
        )
    }

    if (showEditEmergency) {
        EditEmergencyInfoSheet(
            initialEmergency = profile?.emergency ?: EmergencyInfo(),
            initialRegion = currentRegion,
            initialCustomNumber = customEmergencyNumber,
            getCustomNumberForRegion = getCustomNumberForRegion,
            onDismiss = { showEditEmergency = false },
            onSave = { region, customNum, info ->
                onSaveProfile(
                    profile?.firstName.orEmpty(),
                    region,
                    customNum,
                    profile?.birthDate,
                    false,
                    profile?.sex,
                    false,
                    aiOn,
                    info
                )
                showEditEmergency = false
            }
        )
    }

    if (showAppearance) {
        AppearancePickerDialog(
            selectedMode = appearanceMode,
            onPick = onChangeAppearance,
            onDismiss = { showAppearance = false }
        )
    }

    if (showConfirmSignOut) {
        AlertDialog(
            onDismissRequest = { showConfirmSignOut = false },
            title = { Text("Sign out?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Your reminders stop on this phone until you sign in again. Emergency still works.",
                    style = MaterialTheme.typography.bodyLarge
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmSignOut = false
                        onSignOut()
                    }
                ) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmSignOut = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditProfileDetailsSheet(
    initialFirstName: String,
    initialBirthDate: String?,
    initialSex: String?,
    initialRegion: String,
    initialCustomEmergency: String?,
    getCustomNumberForRegion: (String) -> String?,
    onDismiss: () -> Unit,
    onSave: (
        firstName: String,
        birthDate: String?,
        sex: String?,
        region: String,
        customEmergency: String?
    ) -> Unit
) {
    var firstName by remember { mutableStateOf(initialFirstName) }
    var birthDate by remember { mutableStateOf(initialBirthDate) }
    var sex by remember { mutableStateOf(initialSex) }
    var region by remember { mutableStateOf(initialRegion) }
    var customNumber by remember { mutableStateOf(initialCustomEmergency.orEmpty()) }
    var customNumberError by remember { mutableStateOf<String?>(null) }
    var pickingRegion by remember { mutableStateOf(false) }

    val cs = MaterialTheme.colorScheme
    val regionName = EmergencyDirectory.regionNameFor(region)
    val standardNumber = EmergencyDirectory.emergencyNumberFor(region)
    val activeNumber = EmergencyDirectory.cleanEmergencyNumber(customNumber) ?: standardNumber

    RenokoBottomSheet(
        title = "Region and details",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            RenokoTextField(
                label = "First name (optional)",
                value = firstName,
                onValueChange = { firstName = it },
                placeholder = "Your first name",
                inputTestTag = "profile_first_name_input"
            )

            BirthdayAgeAndSexFields(
                birthDateIso = birthDate,
                onBirthDateChange = { birthDate = it },
                sex = sex,
                onSexChange = { sex = it }
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Region",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                RenokoCard(
                    modifier = Modifier
                        .clickable { pickingRegion = true }
                        .testTag("profile_region_picker_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = regionName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (activeNumber != standardNumber) {
                                    "Custom emergency number $activeNumber (standard: $standardNumber)"
                                } else {
                                    "Emergency number $standardNumber"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = RenokoIcons.ChevronRight,
                            contentDescription = "Change region",
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            RenokoTextField(
                label = "Custom emergency number for $regionName (optional)",
                value = customNumber,
                onValueChange = {
                    customNumber = it
                    customNumberError = null
                },
                placeholder = "Standard: $standardNumber (e.g. 117 or local hotline)",
                error = customNumberError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                inputTestTag = "profile_custom_emergency_input"
            )

            if (customNumber.isNotBlank()) {
                RenokoButton(
                    label = "Use the standard number ($standardNumber)",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        customNumber = ""
                        customNumberError = null
                    },
                    modifier = Modifier.testTag("profile_reset_emergency_button")
                )
            }

            Spacer(Modifier.height(4.dp))

            RenokoButton(
                label = "Save",
                block = true,
                onClick = {
                    val trimmed = customNumber.trim()
                    if (trimmed.isEmpty()) {
                        onSave(firstName.trim(), birthDate, sex, region, null)
                    } else {
                        val err = EmergencyDirectory.emergencyNumberError(trimmed)
                        if (err != null) {
                            customNumberError = err
                        } else {
                            val cleaned = EmergencyDirectory.cleanEmergencyNumber(trimmed)
                            val customToSave = if (cleaned == standardNumber) null else cleaned
                            onSave(firstName.trim(), birthDate, sex, region, customToSave)
                        }
                    }
                },
                modifier = Modifier.testTag("save_profile_button")
            )

            RenokoButton(
                label = "Cancel",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = onDismiss
            )
        }
    }

    if (pickingRegion) {
        RegionPickerDialog(
            selectedCode = region,
            customEmergencyNumber = EmergencyDirectory.cleanEmergencyNumber(customNumber),
            onPick = { pickedCode ->
                region = pickedCode
                customNumber = getCustomNumberForRegion(pickedCode).orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onSaveCustomNumber = { savedCustom ->
                customNumber = savedCustom.orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onDismiss = { pickingRegion = false }
        )
    }
}

private val BLOOD_TYPES = listOf("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditEmergencyInfoSheet(
    initialEmergency: EmergencyInfo,
    initialRegion: String,
    initialCustomNumber: String?,
    getCustomNumberForRegion: (String) -> String?,
    onDismiss: () -> Unit,
    onSave: (region: String, customNumber: String?, info: EmergencyInfo) -> Unit
) {
    var region by remember { mutableStateOf(initialRegion) }
    var customNumber by remember { mutableStateOf(initialCustomNumber.orEmpty()) }
    var customNumberError by remember { mutableStateOf<String?>(null) }
    var bloodType by remember { mutableStateOf(initialEmergency.bloodType.orEmpty()) }
    var allergies by remember { mutableStateOf(initialEmergency.allergies.orEmpty()) }
    var conditions by remember { mutableStateOf(initialEmergency.conditions.orEmpty()) }
    var pickingRegion by remember { mutableStateOf(false) }

    val cs = MaterialTheme.colorScheme
    val regionName = EmergencyDirectory.regionNameFor(region)
    val standardNumber = EmergencyDirectory.emergencyNumberFor(region)
    val activeNumber = EmergencyDirectory.cleanEmergencyNumber(customNumber) ?: standardNumber

    RenokoBottomSheet(
        title = "Emergency",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Region",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                RenokoCard(
                    modifier = Modifier
                        .clickable { pickingRegion = true }
                        .testTag("emergency_region_picker_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = regionName,
                                style = MaterialTheme.typography.bodyLarge,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (activeNumber != standardNumber) {
                                    "Custom number $activeNumber (standard: $standardNumber)"
                                } else {
                                    "Standard emergency number $standardNumber"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = RenokoIcons.ChevronRight,
                            contentDescription = "Change region",
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            RenokoTextField(
                label = "Custom emergency number for $regionName (optional)",
                value = customNumber,
                onValueChange = {
                    customNumber = it
                    customNumberError = null
                },
                placeholder = "Standard: $standardNumber (e.g. 117 or local hotline)",
                error = customNumberError,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                inputTestTag = "emergency_custom_number_input"
            )

            if (customNumber.isNotBlank()) {
                RenokoButton(
                    label = "Use the standard number ($standardNumber)",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        customNumber = ""
                        customNumberError = null
                    },
                    modifier = Modifier.testTag("emergency_reset_standard_button")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Blood type (optional)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BLOOD_TYPES.forEach { bt ->
                        val selected = bloodType.equals(bt, ignoreCase = true)
                        Surface(
                            onClick = { bloodType = if (selected) "" else bt },
                            shape = CircleShape,
                            color = if (selected) cs.primary else cs.surface,
                            border = BorderStroke(1.dp, if (selected) cs.primary else cs.outline),
                            modifier = Modifier
                                .defaultMinSize(minWidth = 56.dp, minHeight = 44.dp)
                                .testTag("blood_type_chip_$bt")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = bt,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) cs.onPrimary else cs.onSurface
                                )
                            }
                        }
                    }
                }
                if (bloodType.isNotBlank()) {
                    RenokoButton(
                        label = "I do not know my blood type",
                        variant = RenokoButtonStyle.TEXT,
                        onClick = { bloodType = "" }
                    )
                }
            }

            RenokoTextField(
                label = "Allergies (optional)",
                value = allergies,
                onValueChange = { allergies = it },
                placeholder = "For example, penicillin, peanuts",
                singleLine = false,
                maxLines = 3,
                inputTestTag = "emergency_allergies_input"
            )

            RenokoTextField(
                label = "Health conditions (optional)",
                value = conditions,
                onValueChange = { conditions = it },
                placeholder = "For example, high blood pressure, diabetes",
                singleLine = false,
                maxLines = 3,
                inputTestTag = "emergency_conditions_input"
            )

            Spacer(Modifier.height(4.dp))

            RenokoButton(
                label = "Save",
                block = true,
                onClick = {
                    val trimmed = customNumber.trim()
                    if (trimmed.isNotEmpty()) {
                        val err = EmergencyDirectory.emergencyNumberError(trimmed)
                        if (err != null) {
                            customNumberError = err
                            return@RenokoButton
                        }
                    }
                    val cleaned = if (trimmed.isEmpty()) null else EmergencyDirectory.cleanEmergencyNumber(trimmed)
                    val customToSave = if (cleaned == standardNumber) null else cleaned
                    onSave(
                        region,
                        customToSave,
                        EmergencyInfo(
                            contacts = initialEmergency.contacts,
                            bloodType = bloodType.trim().ifEmpty { null },
                            allergies = allergies.trim().ifEmpty { null },
                            conditions = conditions.trim().ifEmpty { null }
                        )
                    )
                },
                modifier = Modifier.testTag("save_emergency_info_button")
            )

            RenokoButton(
                label = "Cancel",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = onDismiss
            )
        }
    }

    if (pickingRegion) {
        RegionPickerDialog(
            selectedCode = region,
            customEmergencyNumber = EmergencyDirectory.cleanEmergencyNumber(customNumber),
            onPick = { pickedCode ->
                region = pickedCode
                customNumber = getCustomNumberForRegion(pickedCode).orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onSaveCustomNumber = { savedCustom ->
                customNumber = savedCustom.orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onDismiss = { pickingRegion = false }
        )
    }
}
