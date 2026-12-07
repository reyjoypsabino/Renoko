package com.renoko.app

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.Timestamp
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.DailyHealthGuidance
import com.renoko.app.data.DoseStatus
import com.renoko.app.data.EmergencyInfo
import com.renoko.app.data.HealthConnectAvailability
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.data.HealthConnectStatus
import com.renoko.app.data.LocalAppLanguage
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.data.LocalPrefsStore
import com.renoko.app.data.MedicineRecord
import com.renoko.app.data.ScheduledDose
import com.renoko.app.data.UserProfile
import com.renoko.app.data.VitalRecord
import com.renoko.app.data.stringsFor
import com.renoko.app.ui.screens.AskScreen
import com.renoko.app.ui.screens.HelpScreen
import com.renoko.app.ui.screens.MedsScreen
import com.renoko.app.ui.screens.ProfileScreen
import com.renoko.app.ui.screens.TodayScreen
import com.renoko.app.ui.screens.VitalsScreen
import com.renoko.app.ui.screens.WelcomeScreen
import com.renoko.app.ui.theme.RenokoTheme
import com.renoko.app.viewmodel.ChatMessage
import com.renoko.app.viewmodel.DailyGuidanceState
import com.renoko.app.viewmodel.RenokoUiState
import com.renoko.app.viewmodel.SmartwatchSyncUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class RenokoUiCujRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleUiState(): RenokoUiState = RenokoUiState(
        isLoading = false,
        profile = UserProfile(
            firstName = "Rey",
            region = "PH",
            birthDate = "1992-04-12",
            sex = "female",
            aiConsent = true,
            onboardedAt = Timestamp.now(),
            emergency = EmergencyInfo(
                bloodType = "O+",
                allergies = "Penicillin",
                conditions = "Hypertension"
            )
        ),
        medicines = listOf(
            MedicineRecord(
                id = "med_1",
                name = "Amlodipine",
                strength = "5 mg",
                amount = "1 tablet",
                food = "with",
                times = listOf("08:00"),
                pillsLeft = 24
            )
        ),
        todaySchedule = listOf(
            ScheduledDose(
                id = "med_1_today_0800",
                medicineId = "med_1",
                medicineName = "Amlodipine 5 mg",
                amount = "1 tablet",
                foodRule = "With food",
                date = "2026-12-07",
                time = "08:00",
                status = DoseStatus.NEXT
            )
        ),
        vitals = listOf(
            VitalRecord(
                id = "hc_hr_100",
                type = "heart-rate",
                value = 72.0,
                unit = "bpm",
                measuredAt = Timestamp(Date()),
                source = "device",
                sourceLabel = "Samsung Galaxy Watch"
            ),
            VitalRecord(
                id = "bp_manual_1",
                type = "blood-pressure",
                systolic = 118,
                diastolic = 76,
                pulse = 70,
                unit = "mmHg",
                measuredAt = Timestamp(Date()),
                source = "manual"
            )
        )
    )

    @Test
    fun `local prefs store persists language region custom emergency and appearance`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = LocalPrefsStore(context)

        prefs.setLanguage(AppLanguage.FIL)
        assertEquals(AppLanguage.FIL, prefs.getLanguage())

        prefs.setRegion("PH")
        prefs.setCustomEmergencyNumber("PH", "117")
        assertEquals("PH", prefs.getRegion())
        assertEquals("117", prefs.getCustomEmergencyNumber("PH"))

        prefs.setAppearance(AppearanceMode.DARK)
        assertEquals(AppearanceMode.DARK, prefs.getAppearance())
    }

    @Test
    fun `welcome screen switches language and opens legal terms`() {
        var selectedLang = AppLanguage.EN

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides selectedLang,
                LocalAppStrings provides stringsFor(selectedLang)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    WelcomeScreen(
                        emergencyNumber = "911",
                        selectedLanguage = selectedLang,
                        onSelectLanguage = { selectedLang = it },
                        onAuthSuccess = {},
                        onContinueWithEmail = {},
                        onOpenEmergencyHelp = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("welcome_language_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("language_option_fil").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.FIL, selectedLang)

        composeRule.onNodeWithTag("welcome_terms_link").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Terms of Use", substring = true).assertIsDisplayed()
    }

    @Test
    fun `today screen displays daily guidance dose action and water logging`() {
        var waterTapped = false
        var doseTaken: ScheduledDose? = null

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    TodayScreen(
                        uiState = sampleUiState(),
                        displayName = "Rey",
                        waterGlasses = 3,
                        dailyGuidanceState = DailyGuidanceState.Ready(
                            DailyHealthGuidance(
                                headline = "Stay steady with morning meds",
                                tip = "Take Amlodipine with breakfast and sip a glass of water.",
                                actionLabel = "Log a glass",
                                actionTarget = "water",
                                askPrompt = "How can I stay hydrated safely today?"
                            )
                        ),
                        appearanceMode = AppearanceMode.LIGHT,
                        onSelectAppearance = {},
                        onOpenProfile = {},
                        onOpenScanPrescription = {},
                        onTakeDose = { doseTaken = it },
                        onSnoozeDose = {},
                        onSkipDose = {},
                        onAddWater = { waterTapped = true },
                        onRefreshGuidance = {},
                        onEnableAiGuidance = {},
                        onAskRenokoWithPrompt = {},
                        onNavigateToMeds = {},
                        onNavigateToCheckups = {},
                        onNavigateToVitals = {},
                        onNavigateToAsk = {},
                        onNavigateToHelp = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Stay steady with morning meds"))
        composeRule.onNodeWithText("Stay steady with morning meds").assertIsDisplayed()
        composeRule.onNodeWithTag("today_guidance_action_button").performClick()
        composeRule.waitForIdle()
        assertTrue(waterTapped)

        composeRule.onAllNodesWithText("Amlodipine 5 mg").onFirst().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("next_dose_take_button"))
        composeRule.onNodeWithTag("next_dose_take_button").performClick()
        composeRule.waitForIdle()
        assertEquals("med_1", doseTaken?.medicineId)
    }

    @Test
    fun `vitals screen displays smartwatch synced badge and connected devices sheet`() {
        var syncTriggered = false
        val connectedWatchState = SmartwatchSyncUiState(
            status = HealthConnectStatus(
                availability = HealthConnectAvailability.AVAILABLE,
                grantedPermissions = HealthConnectManager.REQUIRED_PERMISSIONS
            ),
            lastSyncMessage = "Synced 2 new vital readings from your smartwatch."
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    VitalsScreen(
                        uiState = sampleUiState(),
                        smartwatchState = connectedWatchState,
                        onRefreshSmartwatchStatus = {},
                        onSmartwatchPermissionsResult = {},
                        onSyncSmartwatchVitals = { syncTriggered = true },
                        onAskRenoko = {},
                        onAddBloodPressure = { _, _, _, _ -> },
                        onAddSingleVital = { _, _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Synced from Samsung Galaxy Watch"))
        composeRule.onNodeWithText("Synced from Samsung Galaxy Watch").assertIsDisplayed()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("vitals_quick_sync_watch_row"))
        composeRule.onNodeWithTag("vitals_quick_sync_watch_row").performClick()
        composeRule.waitForIdle()
        assertTrue(syncTriggered)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("vitals_connect_watch_row"))
        composeRule.onNodeWithTag("vitals_connect_watch_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Smartwatches & devices").assertIsDisplayed()
        composeRule.onNodeWithText("Connected via Health Connect").assertIsDisplayed()
        composeRule.onNodeWithText("Heart rate (bpm)").assertIsDisplayed()
        composeRule.onNodeWithTag("sync_smartwatch_now_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `meds screen shows saved medicine and opens scan prescription`() {
        var scanOpened = false

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    MedsScreen(
                        uiState = sampleUiState(),
                        selectedSegment = 0,
                        onSegmentSelected = {},
                        onOpenScanPrescription = { scanOpened = true },
                        onAskRenoko = { _, _ -> },
                        onAddMedicine = { _, _, _, _, _, _, _, _, _ -> },
                        onToggleReminders = { _, _ -> },
                        onDeleteMedicine = {},
                        onAddAppointment = { _, _, _, _, _, _ -> },
                        onDeleteAppointment = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Amlodipine", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Scan prescription").performClick()
        composeRule.waitForIdle()
        assertTrue(scanOpened)
    }

    @Test
    fun `ask screen renders chat messages emergency card and language button`() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    AskScreen(
                        uiState = sampleUiState(),
                        waterGlasses = 3,
                        messages = listOf(
                            ChatMessage.User("u1", "What is Amlodipine for?"),
                            ChatMessage.Assistant("a1", "Amlodipine is commonly used to help relax blood vessels and lower blood pressure."),
                            ChatMessage.Emergency("e1", crisis = false)
                        ),
                        isBusy = false,
                        emergencyNumber = "911",
                        regionName = "Philippines",
                        regionCode = "PH",
                        customNumberActive = false,
                        selectedLanguage = AppLanguage.EN,
                        onSelectLanguage = {},
                        onRegionChanged = {},
                        onCustomNumberChanged = {},
                        onSend = {},
                        onClearChat = {},
                        onUrgentTap = {},
                        onAcceptConsent = { _, _ -> },
                        onDeclineConsent = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ask_language_button").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("What is Amlodipine for?"))
        composeRule.onNodeWithText("What is Amlodipine for?").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasText("Call 911", substring = true))
        composeRule.onNodeWithText("Call 911", substring = true).assertIsDisplayed()
    }

    @Test
    fun `help screen shows medical ID and expands offline first aid guide`() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    HelpScreen(
                        emergencyNumber = "911",
                        regionName = "Philippines",
                        regionCode = "PH",
                        customNumberActive = false,
                        emergencyInfo = sampleUiState().profile?.emergency,
                        onRegionChanged = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("My Medical ID").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("first_aid_cpr"))
        composeRule.onNodeWithTag("first_aid_cpr").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("100 to 120 pushes", substring = true).assertIsDisplayed()
    }

    @Test
    fun `profile screen shows account email and opens connected devices sheet`() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    ProfileScreen(
                        uiState = sampleUiState(),
                        email = "reyjoypsabino@gmail.com",
                        appearanceMode = AppearanceMode.LIGHT,
                        selectedLanguage = AppLanguage.EN,
                        currentRegion = "PH",
                        customEmergencyNumber = null,
                        smartwatchState = SmartwatchSyncUiState(
                            status = HealthConnectStatus(
                                availability = HealthConnectAvailability.AVAILABLE,
                                grantedPermissions = emptySet()
                            )
                        ),
                        onBack = {},
                        onChangeAppearance = {},
                        onChangeLanguage = {},
                        onSaveProfile = { _, _, _, _, _, _, _, _, _ -> },
                        onSignOut = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("reyjoypsabino@gmail.com").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("profile_connected_devices_row"))
        composeRule.onNodeWithTag("profile_connected_devices_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Smartwatches & devices").assertIsDisplayed()
        composeRule.onNodeWithTag("connect_smartwatch_button").performScrollTo().assertIsDisplayed()
    }
}
