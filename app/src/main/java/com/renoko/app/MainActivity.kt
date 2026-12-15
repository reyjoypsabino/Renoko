package com.renoko.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.AppStrings
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.EmergencyDirectory
import com.renoko.app.data.BleWatchManager
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.data.LocalAppLanguage
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.data.LocalPrefsStore
import com.renoko.app.data.RenokoAiRepository
import com.renoko.app.data.RenokoFirestoreRepository
import com.renoko.app.data.stringsFor
import com.renoko.app.firebase.configureAppCheck
import com.renoko.app.firebase.isEmailSignInLink
import com.renoko.app.firebase.signOutFromGoogle
import com.renoko.app.notifications.DEST_CHECKUPS
import com.renoko.app.notifications.DEST_TODAY
import com.renoko.app.notifications.EXTRA_OPEN_DESTINATION
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.screens.AnimatedSplashOverlay
import com.renoko.app.ui.screens.AskScreen
import com.renoko.app.ui.screens.HelpScreen
import com.renoko.app.ui.screens.MedsScreen
import com.renoko.app.ui.screens.NotificationsScreen
import com.renoko.app.ui.screens.OnboardingConsentScreen
import com.renoko.app.ui.screens.OnboardingDetailsScreen
import com.renoko.app.ui.screens.OnboardingDoneScreen
import com.renoko.app.ui.screens.ProfileScreen
import com.renoko.app.ui.screens.RenokoPlusScreen
import com.renoko.app.ui.screens.ScanPrescriptionScreen
import com.renoko.app.ui.screens.TodayScreen
import com.renoko.app.ui.screens.VitalsScreen
import com.renoko.app.ui.screens.WelcomeEmailScreen
import com.renoko.app.ui.screens.WelcomeEmailSentScreen
import com.renoko.app.ui.screens.WelcomeScreen
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.ui.theme.RenokoTheme
import com.renoko.app.viewmodel.RenokoViewModel
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

private enum class RenokoTab(val testTag: String) {
    TODAY("nav_tab_today"),
    MEDS("nav_tab_meds"),
    ASK("nav_tab_ask"),
    VITALS("nav_tab_vitals"),
    HELP("nav_tab_help");

    fun label(strings: AppStrings): String = when (this) {
        TODAY -> strings.tabToday
        MEDS -> strings.tabMeds
        ASK -> strings.tabAsk
        VITALS -> strings.tabVitals
        HELP -> strings.tabHelp
    }

    fun icon(): ImageVector = when (this) {
        TODAY -> RenokoIcons.CalendarCheck
        MEDS -> RenokoIcons.Pill
        ASK -> RenokoIcons.Chat
        VITALS -> RenokoIcons.HeartTab
        HELP -> RenokoIcons.Lifebuoy
    }
}

private enum class WelcomeStep {
    MAIN,
    EMAIL,
    EMAIL_SENT
}

private enum class OnboardingStep {
    CONSENT,
    DETAILS,
    DONE
}

class MainActivity : ComponentActivity() {
    private var incomingEmailLink by mutableStateOf<String?>(null)
    private var pendingNotificationDestination by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        // MUST run before any Firebase AI Logic / Firestore call.
        configureAppCheck(this, intent)
        RenokoReminderScheduler.ensureNotificationChannel(this)
        captureEmailLink(intent)
        captureNotificationDestination(intent)

        setContent {
            RenokoAppRoot(
                incomingEmailLink = incomingEmailLink,
                onConsumeEmailLink = { incomingEmailLink = null },
                pendingNotificationDestination = pendingNotificationDestination,
                onConsumeNotificationDestination = { pendingNotificationDestination = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        captureEmailLink(intent)
        captureNotificationDestination(intent)
    }

    private fun captureEmailLink(intent: Intent?) {
        val url = intent?.data?.toString()
        if (isEmailSignInLink(url)) {
            incomingEmailLink = url
        }
    }

    private fun captureNotificationDestination(intent: Intent?) {
        val dest = intent?.getStringExtra(EXTRA_OPEN_DESTINATION)
        if (!dest.isNullOrBlank()) {
            pendingNotificationDestination = dest
        }
    }
}

@Composable
private fun RenokoAppRoot(
    incomingEmailLink: String? = null,
    onConsumeEmailLink: () -> Unit = {},
    pendingNotificationDestination: String? = null,
    onConsumeNotificationDestination: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { LocalPrefsStore(context) }
    val credentialManager = remember { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()

    var appearanceMode by remember { mutableStateOf(prefs.getAppearance()) }
    var appLanguage by remember { mutableStateOf(prefs.getLanguage()) }
    var localRegion by remember { mutableStateOf(prefs.getRegion()) }
    var customEmergencyNumber by remember { mutableStateOf(prefs.getCustomEmergencyNumber(localRegion)) }
    val appStrings = remember(appLanguage) { stringsFor(appLanguage) }

    var currentUser by remember { mutableStateOf<FirebaseUser?>(Firebase.auth.currentUser) }
    var authChecked by remember { mutableStateOf(Firebase.auth.currentUser != null) }
    var justSignedIn by rememberSaveable { mutableStateOf(false) }
    var showOfflineHelp by rememberSaveable { mutableStateOf(false) }
    var welcomeStep by rememberSaveable { mutableStateOf(WelcomeStep.MAIN) }
    var pendingEmail by rememberSaveable { mutableStateOf(prefs.getPendingEmail().orEmpty()) }

    LaunchedEffect(incomingEmailLink) {
        if (!incomingEmailLink.isNullOrBlank() && currentUser == null) {
            showOfflineHelp = false
            welcomeStep = WelcomeStep.EMAIL_SENT
        }
    }

    // Hold Figma animated splash for 3 full seconds after first frame before revealing sign-in/sign-up
    var minSplashElapsed by remember { mutableStateOf(false) }
    var splashMounted by remember { mutableStateOf(true) }
    var authenticatedReady by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        delay(3000L)
        minSplashElapsed = true
    }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val wasSignedOutOnWelcome = currentUser == null && authChecked
            currentUser = auth.currentUser
            if (auth.currentUser != null && wasSignedOutOnWelcome) {
                justSignedIn = true
            }
            authChecked = true
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val offlineEmergencyNumber = customEmergencyNumber ?: EmergencyDirectory.emergencyNumberFor(localRegion)
    val offlineRegionName = EmergencyDirectory.regionNameFor(localRegion)

    val appReady = authChecked && (currentUser == null || authenticatedReady)
    val splashVisible = !(minSplashElapsed && appReady)

    CompositionLocalProvider(
        LocalAppLanguage provides appLanguage,
        LocalAppStrings provides appStrings
    ) {
        RenokoTheme(appearanceMode = appearanceMode) {
            Box(modifier = Modifier.fillMaxSize()) {
                val user = currentUser
                if (authChecked && (user != null || minSplashElapsed)) {
                    if (user == null) {
                        if (showOfflineHelp) {
                            HelpScreen(
                                emergencyNumber = offlineEmergencyNumber,
                                regionName = offlineRegionName,
                                regionCode = localRegion,
                                customNumberActive = !customEmergencyNumber.isNullOrBlank(),
                                emergencyInfo = null,
                                onRegionChanged = { code ->
                                    localRegion = code
                                    prefs.setRegion(code)
                                    customEmergencyNumber = prefs.getCustomEmergencyNumber(code)
                                },
                                onCustomNumberChanged = { customNum ->
                                    prefs.setCustomEmergencyNumber(localRegion, customNum)
                                    customEmergencyNumber = prefs.getCustomEmergencyNumber(localRegion)
                                },
                                showBackButton = true,
                                onBack = { showOfflineHelp = false }
                            )
                        } else {
                            when (welcomeStep) {
                                WelcomeStep.MAIN -> WelcomeScreen(
                                    emergencyNumber = offlineEmergencyNumber,
                                    selectedLanguage = appLanguage,
                                    onSelectLanguage = { lang ->
                                        appLanguage = lang
                                        prefs.setLanguage(lang)
                                    },
                                    onAuthSuccess = {
                                        justSignedIn = true
                                        currentUser = Firebase.auth.currentUser
                                        showOfflineHelp = false
                                        welcomeStep = WelcomeStep.MAIN
                                    },
                                    onContinueWithEmail = { welcomeStep = WelcomeStep.EMAIL },
                                    onOpenEmergencyHelp = { showOfflineHelp = true }
                                )
                            WelcomeStep.EMAIL -> WelcomeEmailScreen(
                                emergencyNumber = offlineEmergencyNumber,
                                initialEmail = pendingEmail,
                                onBack = { welcomeStep = WelcomeStep.MAIN },
                                onEmailSent = { sentEmail ->
                                    pendingEmail = sentEmail
                                    prefs.setPendingEmail(sentEmail)
                                    welcomeStep = WelcomeStep.EMAIL_SENT
                                },
                                onAuthSuccess = {
                                    justSignedIn = true
                                    currentUser = Firebase.auth.currentUser
                                    showOfflineHelp = false
                                    welcomeStep = WelcomeStep.MAIN
                                }
                            )
                            WelcomeStep.EMAIL_SENT -> WelcomeEmailSentScreen(
                                emergencyNumber = offlineEmergencyNumber,
                                initialEmail = pendingEmail,
                                incomingLink = incomingEmailLink,
                                onBack = { welcomeStep = WelcomeStep.EMAIL },
                                onUseDifferentEmail = {
                                    onConsumeEmailLink()
                                    welcomeStep = WelcomeStep.EMAIL
                                },
                                onAuthSuccess = {
                                    justSignedIn = true
                                    prefs.setPendingEmail(null)
                                    pendingEmail = ""
                                    onConsumeEmailLink()
                                    currentUser = Firebase.auth.currentUser
                                    showOfflineHelp = false
                                    welcomeStep = WelcomeStep.MAIN
                                }
                            )
                        }
                    }
                } else {
                    key(user.uid) {
                        AuthenticatedRenokoApp(
                            user = user,
                            prefs = prefs,
                            appearanceMode = appearanceMode,
                            appLanguage = appLanguage,
                            localRegion = localRegion,
                            customEmergencyNumber = customEmergencyNumber,
                            justSignedIn = justSignedIn,
                            pendingNotificationDestination = pendingNotificationDestination,
                            onConsumeNotificationDestination = onConsumeNotificationDestination,
                            onClearJustSignedIn = { justSignedIn = false },
                            onReadyChanged = { authenticatedReady = it },
                            onChangeAppearance = { mode ->
                                appearanceMode = mode
                                prefs.setAppearance(mode)
                            },
                            onChangeLanguage = { lang ->
                                appLanguage = lang
                                prefs.setLanguage(lang)
                            },
                            onSwitchRegion = { code ->
                                localRegion = code
                                prefs.setRegion(code)
                                customEmergencyNumber = prefs.getCustomEmergencyNumber(code)
                            },
                            onUpdateLocalRegion = { code, customNum ->
                                localRegion = code
                                prefs.setRegion(code)
                                prefs.setCustomEmergencyNumber(code, customNum)
                                customEmergencyNumber = prefs.getCustomEmergencyNumber(code)
                            },
                            onSignOut = {
                                RenokoReminderScheduler.cancelAllReminders(context)
                                signOutFromGoogle(
                                    credentialManager = credentialManager,
                                    scope = scope,
                                    onSignOutComplete = {
                                        currentUser = null
                                        justSignedIn = false
                                        authenticatedReady = false
                                        showOfflineHelp = false
                                    }
                                )
                            }
                        )
                    }
                }
            }

            if (splashMounted) {
                AnimatedSplashOverlay(
                    visible = splashVisible,
                    onHidden = { splashMounted = false }
                )
            }
        }
    }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthenticatedRenokoApp(
    user: FirebaseUser,
    prefs: LocalPrefsStore,
    appearanceMode: AppearanceMode,
    appLanguage: AppLanguage,
    localRegion: String,
    customEmergencyNumber: String?,
    justSignedIn: Boolean,
    pendingNotificationDestination: String? = null,
    onConsumeNotificationDestination: () -> Unit = {},
    onClearJustSignedIn: () -> Unit,
    onReadyChanged: (Boolean) -> Unit,
    onChangeAppearance: (AppearanceMode) -> Unit,
    onChangeLanguage: (AppLanguage) -> Unit,
    onSwitchRegion: (regionCode: String) -> Unit,
    onUpdateLocalRegion: (regionCode: String, customNumber: String?) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current
    val defaultFirstName = remember(user.displayName) {
        user.displayName?.trim()?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
    }
    val viewModel: RenokoViewModel = viewModel(
        key = user.uid,
        factory = viewModelFactory {
            initializer {
                RenokoViewModel(
                    repository = RenokoFirestoreRepository(context.applicationContext),
                    aiRepository = RenokoAiRepository(),
                    healthConnectManager = HealthConnectManager(context.applicationContext),
                    bleWatchManager = BleWatchManager(context.applicationContext),
                    defaultFirstName = defaultFirstName,
                    defaultRegion = localRegion,
                    initialLanguage = appLanguage,
                    localPrefs = prefs
                )
            }
        }
    )

    LaunchedEffect(appLanguage) {
        viewModel.setLanguage(appLanguage)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshSmartwatchStatus(autoSyncIfConnected = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val waterGlasses by viewModel.waterGlasses.collectAsStateWithLifecycle()
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val smartwatchState by viewModel.smartwatchState.collectAsStateWithLifecycle()
    val bleWatchState by viewModel.bleWatchState.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val configuredUpdateRepo by viewModel.configuredUpdateRepo.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()

    val isReady = !uiState.isLoading && uiState.profile != null
    LaunchedEffect(isReady) {
        onReadyChanged(isReady)
    }

    var activeTab by rememberSaveable { mutableStateOf(RenokoTab.TODAY) }
    var medsSegment by rememberSaveable { mutableIntStateOf(0) }
    var showProfile by rememberSaveable { mutableStateOf(false) }
    var showRenokoPlus by rememberSaveable { mutableStateOf(false) }
    var showNotifications by rememberSaveable { mutableStateOf(false) }
    var showScanPrescription by rememberSaveable { mutableStateOf(false) }
    var onboardingStep by rememberSaveable { mutableStateOf(OnboardingStep.CONSENT) }
    var replayOnboarding by rememberSaveable { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    val showingOnboarding = uiState.profile?.onboardedAt == null || replayOnboarding

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            RenokoReminderScheduler.syncReminders(
                context = context,
                medicines = uiState.medicines,
                doseRecords = uiState.doseRecords,
                appointments = uiState.appointments
            )
        }
    }

    // Automatically keep Android AlarmManager reminders synced whenever medicines, snoozes, or check-ups change.
    LaunchedEffect(uiState.medicines, uiState.doseRecords, uiState.appointments, uiState.isLoading) {
        if (!uiState.isLoading) {
            RenokoReminderScheduler.syncReminders(
                context = context,
                medicines = uiState.medicines,
                doseRecords = uiState.doseRecords,
                appointments = uiState.appointments
            )
        }
    }

    // On Android 13+, request POST_NOTIFICATIONS once when an onboarded user has active reminders.
    LaunchedEffect(
        showingOnboarding,
        justSignedIn,
        uiState.isLoading,
        uiState.medicines,
        uiState.appointments
    ) {
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !uiState.isLoading &&
            !showingOnboarding &&
            !justSignedIn &&
            !prefs.hasRequestedNotificationPermission() &&
            !RenokoReminderScheduler.hasNotificationPermission(context)
        ) {
            val hasActiveReminders = uiState.medicines.any { it.remindersOn } ||
                uiState.appointments.any { it.reminder != "none" }
            if (hasActiveReminders) {
                prefs.markNotificationPermissionRequested()
                RenokoReminderScheduler.ensureNotificationChannel(context)
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Route directly to the relevant tab when opened from a background reminder notification.
    LaunchedEffect(pendingNotificationDestination, isReady, showingOnboarding) {
        val dest = pendingNotificationDestination
        if (!dest.isNullOrBlank() && isReady && !showingOnboarding) {
            showProfile = false
            showRenokoPlus = false
            showNotifications = false
            showScanPrescription = false
            when (dest) {
                DEST_CHECKUPS -> {
                    medsSegment = 1
                    activeTab = RenokoTab.MEDS
                }
                DEST_TODAY -> {
                    activeTab = RenokoTab.TODAY
                }
            }
            onConsumeNotificationDestination()
        }
    }

    LaunchedEffect(actionError, showingOnboarding) {
        val err = actionError
        if (err != null && !showingOnboarding) {
            snackbarHostState.showSnackbar(err)
            viewModel.clearActionError()
        }
    }

    LaunchedEffect(uiState.syncError) {
        val syncErr = uiState.syncError
        if (syncErr != null) {
            snackbarHostState.showSnackbar(syncErr)
        }
    }

    val effectiveRegion = uiState.profile?.region?.takeIf { it.isNotBlank() } ?: localRegion
    LaunchedEffect(effectiveRegion) {
        if (effectiveRegion != localRegion) {
            onSwitchRegion(effectiveRegion)
        }
    }
    val effectiveRegionName = EmergencyDirectory.regionNameFor(effectiveRegion)
    val effectiveCustomNumber = if (effectiveRegion == localRegion) {
        customEmergencyNumber
    } else {
        prefs.getCustomEmergencyNumber(effectiveRegion)
    }
    val effectiveEmergencyNumber = effectiveCustomNumber ?: EmergencyDirectory.emergencyNumberFor(effectiveRegion)
    val displayName = uiState.profile?.firstName?.takeIf { it.isNotBlank() }
        ?: defaultFirstName
        ?: ""

    if (!isReady) {
        return
    }

    // Multi-step Figma onboarding: Consent -> Details -> You are all set
    if (showingOnboarding) {
        when (onboardingStep) {
            OnboardingStep.CONSENT -> OnboardingConsentScreen(
                emergencyNumber = effectiveEmergencyNumber,
                initialAiConsent = uiState.profile?.aiConsent == true,
                errorMessage = actionError,
                onContinue = { aiConsent ->
                    viewModel.clearActionError()
                    viewModel.saveConsent(aiConsent) {
                        onboardingStep = OnboardingStep.DETAILS
                    }
                }
            )
            OnboardingStep.DETAILS -> OnboardingDetailsScreen(
                initialFirstName = displayName,
                initialRegionCode = effectiveRegion,
                initialCustomEmergencyNumber = effectiveCustomNumber,
                initialBirthDate = uiState.profile?.birthDate,
                initialSex = uiState.profile?.sex,
                selectedLanguage = appLanguage,
                onSelectLanguage = onChangeLanguage,
                getCustomNumberForRegion = { code -> prefs.getCustomEmergencyNumber(code) },
                errorMessage = actionError,
                onBack = {
                    viewModel.clearActionError()
                    onboardingStep = OnboardingStep.CONSENT
                },
                onContinue = { firstName, regionCode, customNum, birthDate, sex ->
                    viewModel.clearActionError()
                    onUpdateLocalRegion(regionCode, customNum)
                    viewModel.updateProfile(
                        firstName = firstName,
                        region = regionCode,
                        birthDate = birthDate,
                        updateBirthDate = true,
                        sex = sex,
                        updateSex = true
                    ) {
                        onboardingStep = OnboardingStep.DONE
                    }
                }
            )
            OnboardingStep.DONE -> OnboardingDoneScreen(
                onFinish = {
                    viewModel.completeOnboarding {
                        onClearJustSignedIn()
                        replayOnboarding = false
                        onboardingStep = OnboardingStep.CONSENT
                    }
                }
            )
        }
        return
    }

    // Returning user who just explicitly logged in from Welcome: show "You are all set" before Today
    if (justSignedIn) {
        OnboardingDoneScreen(
            onFinish = { onClearJustSignedIn() }
        )
        return
    }

    if (showScanPrescription) {
        ScanPrescriptionScreen(
            emergencyNumber = effectiveEmergencyNumber,
            onScanBitmap = { bitmap, onResult -> viewModel.scanPrescription(bitmap, onResult) },
            onSaveMedicines = { meds, onSuccess, onError ->
                viewModel.saveScannedMedicines(meds, onSuccess, onError)
            },
            onClose = { showScanPrescription = false },
            onViewMedicines = {
                showScanPrescription = false
                medsSegment = 0
                activeTab = RenokoTab.MEDS
            }
        )
        return
    }

    val imeVisible = WindowInsets.isImeVisible

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (!showProfile && !showRenokoPlus && !showNotifications && !imeVisible) {
                Column {
                    HorizontalDivider(color = ext.divider)
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        RenokoTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val tabLabel = tab.label(strings)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = tab.icon(),
                                        contentDescription = tabLabel,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = tabLabel,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    selectedTextColor = MaterialTheme.colorScheme.onSurface,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
        ) {
            if (showNotifications) {
                NotificationsScreen(
                    onBack = { showNotifications = false },
                    onOpenMedicines = {
                        showNotifications = false
                        showProfile = false
                        medsSegment = 0
                        activeTab = RenokoTab.MEDS
                    },
                    onOpenCheckups = {
                        showNotifications = false
                        showProfile = false
                        medsSegment = 1
                        activeTab = RenokoTab.MEDS
                    },
                    onSyncRemindersNow = {
                        RenokoReminderScheduler.syncReminders(
                            context = context,
                            medicines = uiState.medicines,
                            doseRecords = uiState.doseRecords,
                            appointments = uiState.appointments
                        )
                    }
                )
            } else if (showRenokoPlus) {
                RenokoPlusScreen(
                    onBack = { showRenokoPlus = false }
                )
            } else if (showProfile) {
                ProfileScreen(
                    uiState = uiState,
                    email = user.email,
                    appearanceMode = appearanceMode,
                    selectedLanguage = appLanguage,
                    currentRegion = effectiveRegion,
                    customEmergencyNumber = effectiveCustomNumber,
                    smartwatchState = smartwatchState,
                    onRefreshSmartwatchStatus = { viewModel.refreshSmartwatchStatus() },
                    onSmartwatchPermissionsResult = { viewModel.onHealthConnectPermissionsResult(it) },
                    onSyncSmartwatchVitals = { viewModel.syncSmartwatchVitals() },
                    bleWatchState = bleWatchState,
                    onRefreshBleStatus = { viewModel.refreshBleWatchStatus() },
                    onStartBleScan = { viewModel.startBleWatchScan() },
                    onStopBleScan = { viewModel.stopBleWatchScan() },
                    onConnectBleWatch = { viewModel.connectBleWatch(it) },
                    onDisconnectBleWatch = { viewModel.disconnectBleWatch() },
                    onSaveLiveBleHeartRate = { viewModel.saveLiveBleVitals() },
                    onTriggerBleMeasurement = { viewModel.triggerBleMeasurement(it) },
                    onStopBleMeasurement = { viewModel.stopBleMeasurement() },
                    updateState = updateState,
                    configuredUpdateRepo = configuredUpdateRepo,
                    onCheckForUpdates = { viewModel.checkForUpdates(manual = true) },
                    onSaveCustomUpdateRepo = { viewModel.saveCustomUpdateRepo(it) },
                    getCustomNumberForRegion = { code -> prefs.getCustomEmergencyNumber(code) },
                    onBack = { showProfile = false },
                    onChangeAppearance = onChangeAppearance,
                    onChangeLanguage = onChangeLanguage,
                    onReplayOnboarding = {
                        showProfile = false
                        onboardingStep = OnboardingStep.CONSENT
                        replayOnboarding = true
                    },
                    onOpenRenokoPlus = { showRenokoPlus = true },
                    onOpenNotifications = { showNotifications = true },
                    onSaveProfile = { firstName, region, customNum, birthDate, updateBirthDate, sex, updateSex, aiConsent, emergencyInfo ->
                        onUpdateLocalRegion(region, customNum)
                        viewModel.updateProfile(
                            firstName = firstName,
                            region = region,
                            birthDate = birthDate,
                            updateBirthDate = updateBirthDate,
                            sex = sex,
                            updateSex = updateSex,
                            aiConsent = aiConsent,
                            emergency = emergencyInfo
                        )
                    },
                    onSignOut = onSignOut
                )
            } else {
                val askRenokoFrom: (String, String) -> Unit = { sourceScreen, prompt ->
                    activeTab = RenokoTab.ASK
                    viewModel.sendChatMessage(prompt, sourceScreen = sourceScreen)
                }

                when (activeTab) {
                    RenokoTab.TODAY -> TodayScreen(
                        uiState = uiState,
                        displayName = displayName,
                        waterGlasses = waterGlasses,
                        appearanceMode = appearanceMode,
                        onSelectAppearance = onChangeAppearance,
                        onOpenProfile = { showProfile = true },
                        onOpenScanPrescription = { showScanPrescription = true },
                        onTakeDose = { viewModel.markDose(it, "taken") },
                        onSnoozeDose = { viewModel.markDose(it, "open", snoozeMinutes = 10L) },
                        onSkipDose = { viewModel.markDose(it, "skipped") },
                        onAddWater = { viewModel.incrementWater() },
                        onNavigateToMeds = {
                            medsSegment = 0
                            activeTab = RenokoTab.MEDS
                        },
                        onNavigateToCheckups = {
                            medsSegment = 1
                            activeTab = RenokoTab.MEDS
                        },
                        onNavigateToVitals = { activeTab = RenokoTab.VITALS },
                        onNavigateToAsk = { activeTab = RenokoTab.ASK },
                        updateState = updateState,
                        onDismissUpdateBanner = { viewModel.dismissUpdateBanner() }
                    )

                    RenokoTab.MEDS -> MedsScreen(
                        uiState = uiState,
                        selectedSegment = medsSegment,
                        onSegmentSelected = { medsSegment = it },
                        onOpenScanPrescription = { showScanPrescription = true },
                        onAskRenoko = askRenokoFrom,
                        onAddMedicine = { name, strength, form, amount, food, times, pillsLeft, notes, onDone ->
                            viewModel.addMedicine(
                                name = name,
                                strength = strength,
                                form = form,
                                amount = amount,
                                food = food,
                                times = times,
                                pillsLeft = pillsLeft,
                                notes = notes,
                                onDone = onDone
                            )
                        },
                        onToggleReminders = { id, enabled -> viewModel.toggleMedicineReminders(id, enabled) },
                        onDeleteMedicine = { viewModel.deleteMedicine(it) },
                        onAddAppointment = { doctor, reason, place, startsAt, reminder, onDone ->
                            viewModel.addAppointment(doctor, reason, place, startsAt, reminder, onDone)
                        },
                        onDeleteAppointment = { viewModel.deleteAppointment(it) },
                        onOpenRenokoPlus = { showRenokoPlus = true },
                        onMarkMedicineCompleted = { viewModel.markMedicineCompleted(it) },
                        onRefillMedicine = { id, pills, days -> viewModel.refillMedicine(id, pills, days) },
                        onClearPastAppointments = { viewModel.clearPastAppointments() },
                        onAddMedicineWithEndDate = { name, strength, form, amount, food, times, pillsLeft, notes, endDate, onDone ->
                            viewModel.addMedicine(
                                name = name,
                                strength = strength,
                                form = form,
                                amount = amount,
                                food = food,
                                times = times,
                                pillsLeft = pillsLeft,
                                notes = notes,
                                endDate = endDate,
                                onDone = onDone
                            )
                        }
                    )

                    RenokoTab.ASK -> AskScreen(
                        uiState = uiState,
                        waterGlasses = waterGlasses,
                        messages = chatMessages,
                        isBusy = isAiBusy,
                        emergencyNumber = effectiveEmergencyNumber,
                        regionName = effectiveRegionName,
                        regionCode = effectiveRegion,
                        customNumberActive = !effectiveCustomNumber.isNullOrBlank(),
                        selectedLanguage = appLanguage,
                        onSelectLanguage = onChangeLanguage,
                        onRegionChanged = { code ->
                            onSwitchRegion(code)
                            viewModel.updateProfile(region = code)
                        },
                        onCustomNumberChanged = { customNum ->
                            onUpdateLocalRegion(effectiveRegion, customNum)
                        },
                        onSend = { viewModel.sendChatMessage(it, sourceScreen = "Ask") },
                        onClearChat = { viewModel.clearChat() },
                        onUrgentTap = { viewModel.showUrgentCardInChat() },
                        onAcceptConsent = { promptId, q -> viewModel.acceptAiConsentAndSend(promptId, q) },
                        onDeclineConsent = { viewModel.declineAiConsent(it) }
                    )

                    RenokoTab.VITALS -> VitalsScreen(
                        uiState = uiState,
                        smartwatchState = smartwatchState,
                        onRefreshSmartwatchStatus = { viewModel.refreshSmartwatchStatus() },
                        onSmartwatchPermissionsResult = { viewModel.onHealthConnectPermissionsResult(it) },
                        onSyncSmartwatchVitals = { viewModel.syncSmartwatchVitals() },
                        bleWatchState = bleWatchState,
                        onRefreshBleStatus = { viewModel.refreshBleWatchStatus() },
                        onStartBleScan = { viewModel.startBleWatchScan() },
                        onStopBleScan = { viewModel.stopBleWatchScan() },
                        onConnectBleWatch = { viewModel.connectBleWatch(it) },
                        onDisconnectBleWatch = { viewModel.disconnectBleWatch() },
                        onSaveLiveBleHeartRate = { viewModel.saveLiveBleVitals() },
                        onTriggerBleMeasurement = { viewModel.triggerBleMeasurement(it) },
                        onStopBleMeasurement = { viewModel.stopBleMeasurement() },
                        onAskRenoko = { prompt -> askRenokoFrom("Vitals", prompt) },
                        onAddBloodPressure = { sys, dia, pulse, onDone ->
                            viewModel.addBloodPressure(sys, dia, pulse, onDone)
                        },
                        onAddSingleVital = { type, value, unit, onDone ->
                            viewModel.addSingleVital(type, value, unit, onDone)
                        }
                    )

                    RenokoTab.HELP -> HelpScreen(
                        emergencyNumber = effectiveEmergencyNumber,
                        regionName = effectiveRegionName,
                        regionCode = effectiveRegion,
                        customNumberActive = !effectiveCustomNumber.isNullOrBlank(),
                        emergencyInfo = uiState.profile?.emergency,
                        onRegionChanged = { code ->
                            onSwitchRegion(code)
                            viewModel.updateProfile(region = code)
                        },
                        onCustomNumberChanged = { customNum ->
                            onUpdateLocalRegion(effectiveRegion, customNum)
                        },
                        showBackButton = false
                    )
                }
            }
        }
    }
}
