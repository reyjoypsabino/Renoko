package com.renoko.app

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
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
import com.renoko.app.data.AppReleaseInfo
import com.renoko.app.data.AppUpdateUiState
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.AppointmentRecord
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
import android.app.NotificationManager
import android.media.AudioAttributes
import com.renoko.app.data.BleDeviceCategory
import com.renoko.app.data.BleMeasurementType
import com.renoko.app.data.BleWatchConnectionStatus
import com.renoko.app.data.BleWatchUiState
import com.renoko.app.data.DiscoveredBleWatch
import com.renoko.app.notifications.REMINDER_VIBRATION_PATTERN
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.components.RenokoSegmentedControl
import com.renoko.app.ui.components.buildClinicsMapsIntents
import com.renoko.app.ui.screens.AskScreen
import com.renoko.app.ui.screens.HelpScreen
import com.renoko.app.ui.screens.MedsScreen
import com.renoko.app.ui.screens.NotificationsScreen
import com.renoko.app.ui.screens.ProfileScreen
import com.renoko.app.ui.screens.RenokoPlusScreen
import com.renoko.app.ui.screens.TodayScreen
import com.renoko.app.ui.screens.VitalsScreen
import com.renoko.app.ui.screens.WelcomeScreen
import com.renoko.app.ui.theme.RenokoTheme
import com.renoko.app.viewmodel.ChatMessage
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
    fun `today screen displays dose action and water logging without health guide`() {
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
                        appearanceMode = AppearanceMode.LIGHT,
                        onSelectAppearance = {},
                        onOpenProfile = {},
                        onOpenScanPrescription = {},
                        onTakeDose = { doseTaken = it },
                        onSnoozeDose = {},
                        onSkipDose = {},
                        onAddWater = { waterTapped = true },
                        onNavigateToMeds = {},
                        onNavigateToCheckups = {},
                        onNavigateToVitals = {},
                        onNavigateToAsk = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_health_guide_card").assertDoesNotExist()

        composeRule.onAllNodesWithText("Amlodipine 5 mg").onFirst().assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("next_dose_take_button"))
        composeRule.onNodeWithTag("next_dose_take_button").performClick()
        composeRule.waitForIdle()
        assertEquals("med_1", doseTaken?.medicineId)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("quick_log_water_button"))
        composeRule.onNodeWithText("Saved · 5 left for goal").assertIsDisplayed()
        composeRule.onNodeWithText("Not saved yet").assertDoesNotExist()
        composeRule.onNodeWithTag("quick_log_water_button").performClick()
        composeRule.waitForIdle()
        assertTrue(waterTapped)
    }

    @Test
    fun `clinics maps intents lock onto device coordinates when available`() {
        val withCoords = buildClinicsMapsIntents(
            latitude = 14.5995,
            longitude = 120.9842,
            regionName = "Philippines"
        )
        assertEquals("com.google.android.apps.maps", withCoords[0].`package`)
        assertEquals("geo:14.59950,120.98420?z=15&q=clinics", withCoords[0].data.toString())
        assertEquals(
            "https://www.google.com/maps/search/clinics/@14.59950,120.98420,15z",
            withCoords[2].data.toString()
        )

        val fallback = buildClinicsMapsIntents(
            latitude = null,
            longitude = null,
            regionName = "Philippines"
        )
        assertEquals("com.google.android.apps.maps", fallback[0].`package`)
        assertEquals("geo:0,0?q=clinics%20near%20me", fallback[0].data.toString())
        assertTrue(fallback[2].data.toString().contains("Philippines"))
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
    fun `ask screen keeps emergency pill unchanged when conversation starts`() {
        var chatMessages by mutableStateOf<List<ChatMessage>>(emptyList())

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    AskScreen(
                        uiState = sampleUiState(),
                        waterGlasses = 3,
                        messages = chatMessages,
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

        val initialBounds = composeRule.onNodeWithTag("emergency_pill_button").getUnclippedBoundsInRoot()

        composeRule.runOnIdle {
            chatMessages = listOf(
                ChatMessage.User("u1", "What is Amlodipine for?"),
                ChatMessage.Assistant("a1", "Amlodipine is commonly used to help relax blood vessels and lower blood pressure."),
                ChatMessage.Emergency("e1", crisis = false)
            )
        }
        composeRule.waitForIdle()

        val afterStartBounds = composeRule.onNodeWithTag("emergency_pill_button").getUnclippedBoundsInRoot()
        assertEquals(initialBounds, afterStartBounds)
        composeRule.onNodeWithTag("ask_new_chat_button").assertIsDisplayed()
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

    @Test
    fun `today banner and profile sheet surface available GitHub release updates`() {
        val sampleRelease = AppReleaseInfo(
            tagName = "v1.0.15",
            versionName = "1.0.15",
            title = "Renoko v1.0.15",
            releaseNotes = "Saved water intake and improved nearby clinic locator.",
            apkDownloadUrl = "https://github.com/rey/renoko/releases/download/v1.0.15/renoko-v1.0.15.apk",
            releasePageUrl = "https://github.com/rey/renoko/releases/tag/v1.0.15"
        )
        var updateState by mutableStateOf<AppUpdateUiState>(
            AppUpdateUiState.UpdateAvailable(
                installedVersion = "1.0.0",
                release = sampleRelease,
                isDismissedForBanner = false
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    TodayScreen(
                        uiState = sampleUiState(),
                        displayName = "Rey",
                        waterGlasses = 2,
                        appearanceMode = AppearanceMode.LIGHT,
                        onSelectAppearance = {},
                        onOpenProfile = {},
                        onOpenScanPrescription = {},
                        onTakeDose = {},
                        onSnoozeDose = {},
                        onSkipDose = {},
                        onAddWater = {},
                        onNavigateToMeds = {},
                        onNavigateToCheckups = {},
                        onNavigateToVitals = {},
                        onNavigateToAsk = {},
                        updateState = updateState,
                        onDismissUpdateBanner = {
                            val current = updateState as AppUpdateUiState.UpdateAvailable
                            updateState = current.copy(isDismissedForBanner = true)
                        }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("today_update_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Update available · v1.0.15").assertIsDisplayed()
        composeRule.onNodeWithTag("today_update_dismiss_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_update_banner").assertDoesNotExist()
    }

    @Test
    fun `profile screen opens app updates sheet with download action`() {
        val sampleRelease = AppReleaseInfo(
            tagName = "v1.0.15",
            versionName = "1.0.15",
            title = "Renoko v1.0.15",
            releaseNotes = "Latest bug fixes and improvements.",
            apkDownloadUrl = "https://github.com/rey/renoko/releases/download/v1.0.15/renoko-v1.0.15.apk",
            releasePageUrl = "https://github.com/rey/renoko/releases/tag/v1.0.15"
        )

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
                        updateState = AppUpdateUiState.UpdateAvailable(
                            installedVersion = "1.0.0",
                            release = sampleRelease
                        ),
                        configuredUpdateRepo = "rey/renoko",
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

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("profile_app_updates_row"))
        composeRule.onNodeWithTag("profile_app_updates_row").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Renoko v1.0.15 is ready").assertIsDisplayed()
        composeRule.onNodeWithTag("profile_update_download_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `renoko plus screen shows figma rates toggles plans and opens payment notice`() {
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    RenokoPlusScreen(onBack = {})
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Renoko Plus").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_plan_yearly").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_plan_monthly").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_comparison_table").assertIsDisplayed()

        // Default yearly plan selected -> CTA shows yearly peso rate
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("plus_subscribe_button"))
        composeRule.onNodeWithText("Subscribe for ₱1,590 a year").assertIsDisplayed()

        // Switch to monthly plan -> CTA updates to monthly peso rate
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("plus_plan_monthly"))
        composeRule.onNodeWithTag("plus_plan_monthly").performClick()
        composeRule.waitForIdle()

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("plus_subscribe_button"))
        composeRule.onNodeWithText("Subscribe for ₱199 a month").assertIsDisplayed()
        composeRule.onNodeWithTag("plus_subscribe_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Subscribing is not available yet").assertIsDisplayed()
    }

    @Test
    fun `notifications screen renders status ringtone vibration controls and shortcuts`() {
        var openedMedicines = false
        var openedCheckups = false
        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    NotificationsScreen(
                        onBack = {},
                        onOpenMedicines = { openedMedicines = true },
                        onOpenCheckups = { openedCheckups = true },
                        onSyncRemindersNow = { 3 }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("notifications_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_status_card").assertIsDisplayed()
        composeRule.onNodeWithTag("notifications_test_button").assertDoesNotExist()
        composeRule.onNodeWithTag("notifications_test_checkup_button").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("notifications_ringtone_row"))
        composeRule.onNodeWithTag("notifications_ringtone_row").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("notifications_vibrate_switch"))
        composeRule.onNodeWithTag("notifications_vibrate_switch").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("notifications_keep_ringing_switch"))
        composeRule.onNodeWithTag("notifications_keep_ringing_switch").assertIsDisplayed()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("notifications_medicines_row"))
        composeRule.onNodeWithTag("notifications_medicines_row").performClick()
        composeRule.waitForIdle()
        assertTrue(openedMedicines)

        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("notifications_checkups_row"))
        composeRule.onNodeWithTag("notifications_checkups_row").performClick()
        composeRule.waitForIdle()
        assertTrue(openedCheckups)
    }

    @Test
    fun `reminder scheduler configures ringtone vibration channel and bumps version on change`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val initial = RenokoReminderScheduler.getAlertSettings(context)
        assertTrue(initial.vibrateEnabled)
        assertTrue(initial.keepRingingUntilDismissed)

        RenokoReminderScheduler.ensureNotificationChannel(context)
        val initialChannel = manager.getNotificationChannel(initial.activeChannelId)
        assertEquals(NotificationManager.IMPORTANCE_HIGH, initialChannel.importance)
        assertTrue(initialChannel.shouldVibrate())
        assertEquals(REMINDER_VIBRATION_PATTERN.toList(), initialChannel.vibrationPattern?.toList())
        assertEquals(AudioAttributes.USAGE_NOTIFICATION_RINGTONE, initialChannel.audioAttributes?.usage)

        val updated = RenokoReminderScheduler.updateAlertSettings(
            context = context,
            ringtoneUri = "content://settings/system/alarm_alert",
            vibrateEnabled = true,
            keepRingingUntilDismissed = false
        )
        assertEquals(initial.channelVersion + 1, updated.channelVersion)
        assertEquals("content://settings/system/alarm_alert", updated.ringtoneUri)
        assertEquals(false, updated.keepRingingUntilDismissed)

        val updatedChannel = manager.getNotificationChannel(updated.activeChannelId)
        assertEquals("content://settings/system/alarm_alert", updatedChannel.sound?.toString())
    }

    @Test
    fun `smartwatch hub supports Aolon setup guide live Bluetooth heart rate SpO2 and watch reminders`() {
        var savedLiveVitals = false
        var triggeredType: BleMeasurementType? = null
        val liveBleState = BleWatchUiState(
            bleSupported = true,
            bluetoothEnabled = true,
            discoveredWatches = listOf(
                DiscoveredBleWatch(
                    name = "Aolon Curve",
                    address = "AA:BB:CC:DD:EE:01",
                    rssi = -58,
                    isBonded = true,
                    advertisesHeartRate = true
                )
            ),
            connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
            connectedWatchName = "Aolon Curve",
            connectedWatchAddress = "AA:BB:CC:DD:EE:01",
            liveHeartRateBpm = 78,
            liveSpO2Percent = 98.0,
            batteryPercent = 86,
            supportsHeartRate = true,
            supportsSpO2 = true,
            supportsBloodPressure = true,
            supportsCrrepaControl = true,
            detectedProtocolLabel = "Aolon / Da Fit BLE"
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    VitalsScreen(
                        uiState = sampleUiState(),
                        smartwatchState = SmartwatchSyncUiState(
                            status = HealthConnectStatus(
                                availability = HealthConnectAvailability.AVAILABLE,
                                grantedPermissions = HealthConnectManager.REQUIRED_PERMISSIONS
                            ),
                            lastSyncedAtMs = System.currentTimeMillis(),
                            lastSyncedCountsByType = mapOf("heart-rate" to 4),
                            missingVitalsHint = "No SpO2 (blood oxygen) readings were found in Health Connect."
                        ),
                        bleWatchState = liveBleState,
                        onSaveLiveBleHeartRate = { savedLiveVitals = true },
                        onTriggerBleMeasurement = { triggeredType = it },
                        onAskRenoko = {},
                        onAddBloodPressure = { _, _, _, _ -> },
                        onAddSingleVital = { _, _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Live BLE card displays HR + SpO2 + Aolon Measure SpO2 trigger directly on VitalsScreen
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("ble_live_hr_card"))
        composeRule.onNodeWithTag("ble_live_bpm_value").assertIsDisplayed()
        composeRule.onNodeWithTag("ble_live_spo2_value").assertIsDisplayed()
        composeRule.onNodeWithTag("ble_measure_spo2_button").performClick()
        composeRule.waitForIdle()
        assertEquals(BleMeasurementType.SPO2, triggeredType)

        composeRule.onNodeWithTag("ble_save_hr_button").performClick()
        composeRule.waitForIdle()
        assertTrue(savedLiveVitals)

        // Open smartwatch hub sheet and verify Aolon setup guide + missing SpO2 hint + Bluetooth + Watch alerts tabs
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("vitals_connect_watch_row"))
        composeRule.onNodeWithTag("vitals_connect_watch_row").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("smartwatch_hub_tabs").assertIsDisplayed()
        composeRule.onNodeWithTag("aolon_companion_guide_card").assertIsDisplayed()
        composeRule.onNodeWithTag("hc_missing_spo2_hint").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Bluetooth").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watch_bluetooth_tab_content").assertIsDisplayed()
        composeRule.onNodeWithTag("ble_scan_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Watch alerts").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("watch_reminders_tab_content").assertIsDisplayed()
        composeRule.onNodeWithTag("watch_reminders_guide_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("watch_test_reminder_button").assertDoesNotExist()
    }

    @Test
    fun `meds screen shows completed prescriptions and separates past checkups with clear all`() {
        var markedCompletedId: String? = null
        var clearedPast = false
        var selectedSegment by mutableStateOf(0)

        val pastDate = Date(System.currentTimeMillis() - 48L * 60L * 60L * 1000L)
        val uiState = sampleUiState().copy(
            medicines = listOf(
                MedicineRecord(
                    id = "m_active",
                    name = "Metformin",
                    strength = "500 mg",
                    amount = "1 tablet",
                    times = listOf("08:00"),
                    pillsLeft = 14
                ),
                MedicineRecord(
                    id = "m_done",
                    name = "Amlodipine",
                    strength = "5 mg",
                    amount = "1 tablet",
                    times = listOf("08:00"),
                    pillsLeft = 0,
                    remindersOn = false
                )
            ),
            appointments = listOf(
                AppointmentRecord(
                    id = "appt_old",
                    doctor = "Dr. Santos",
                    reason = "Blood pressure follow-up",
                    startsAt = Timestamp(pastDate),
                    reminder = "1d"
                )
            )
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    MedsScreen(
                        uiState = uiState,
                        selectedSegment = selectedSegment,
                        onSegmentSelected = { selectedSegment = it },
                        onOpenScanPrescription = {},
                        onAskRenoko = { _, _ -> },
                        onAddMedicine = { _, _, _, _, _, _, _, _, _ -> },
                        onToggleReminders = { _, _ -> },
                        onDeleteMedicine = {},
                        onAddAppointment = { _, _, _, _, _, _ -> },
                        onDeleteAppointment = {},
                        onMarkMedicineCompleted = { markedCompletedId = it },
                        onClearPastAppointments = { clearedPast = true }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Completed Amlodipine appears in Completed prescriptions section with Completed badge
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("completed_medicines_section"))
        composeRule.onNodeWithTag("completed_medicines_section").assertIsDisplayed()
        composeRule.onNodeWithTag("medicine_card_m_done").assertIsDisplayed()
        composeRule.onNodeWithTag("medicine_completed_badge_m_done", useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("All prescribed doses consumed", useUnmergedTree = true).assertIsDisplayed()

        // Active medicine detail dialog exposes "Mark prescription completed"
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("medicine_card_m_active"))
        composeRule.onNodeWithTag("medicine_card_m_active").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("mark_med_completed_m_active").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("m_active", markedCompletedId)

        // Switch to Check-ups segment: passed check-up is NOT shown as upcoming; shows "No upcoming check-ups" + Past check-ups with Clear all
        composeRule.runOnIdle { selectedSegment = 1 }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("No upcoming check-ups").assertIsDisplayed()
        composeRule.onNodeWithText("Check-up today").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("past_checkups_section"))
        composeRule.onNodeWithTag("past_checkups_section").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_past_checkups_button").performClick()
        composeRule.waitForIdle()
        assertTrue(clearedPast)
    }

    @Test
    fun `segmented control keeps equal height and full visibility on narrow phone with large font`() {
        var selected by mutableIntStateOf(0)

        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(baseDensity.density, fontScale = 1.25f)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    Box(modifier = Modifier.width(320.dp)) {
                        RenokoSegmentedControl(
                            options = listOf("Health Connect", "Bluetooth", "Watch alerts"),
                            selectedIndex = selected,
                            onSelect = { selected = it },
                            testTagPrefix = "narrow_watch_tab"
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val tab0 = composeRule.onNodeWithTag("narrow_watch_tab_0").assertIsDisplayed().getUnclippedBoundsInRoot()
        val tab1 = composeRule.onNodeWithTag("narrow_watch_tab_1").assertIsDisplayed().getUnclippedBoundsInRoot()
        val tab2 = composeRule.onNodeWithTag("narrow_watch_tab_2").assertIsDisplayed().getUnclippedBoundsInRoot()

        assertEquals(tab0.top, tab1.top)
        assertEquals(tab0.bottom, tab1.bottom)
        assertEquals(tab0.top, tab2.top)
        assertEquals(tab0.bottom, tab2.bottom)

        composeRule.onNodeWithTag("narrow_watch_tab_1").performClick()
        composeRule.waitForIdle()
        assertEquals(1, selected)
    }

    @Test
    fun `smartwatches and devices hub supports Bluetooth BP cuffs and multi-brand watches`() {
        val cuffBleState = BleWatchUiState(
            bleSupported = true,
            bluetoothEnabled = true,
            discoveredWatches = listOf(
                DiscoveredBleWatch(
                    name = "OMRON HEM-7156T",
                    address = "11:22:33:44:55:66",
                    rssi = -52,
                    isBonded = true,
                    advertisesBloodPressure = true,
                    category = BleDeviceCategory.BP_CUFF
                ),
                DiscoveredBleWatch(
                    name = "Galaxy Watch6",
                    address = "AA:11:22:33:44:55",
                    rssi = -60,
                    isBonded = true,
                    advertisesHeartRate = true,
                    category = BleDeviceCategory.SMARTWATCH
                )
            ),
            connectionStatus = BleWatchConnectionStatus.CONNECTED_LIVE_HR,
            connectedWatchName = "OMRON HEM-7156T",
            connectedWatchAddress = "11:22:33:44:55:66",
            connectedDeviceCategory = BleDeviceCategory.BP_CUFF,
            liveBpSystolic = 122,
            liveBpDiastolic = 78,
            liveHeartRateBpm = 71,
            supportsBloodPressure = true,
            detectedProtocolLabel = "Bluetooth BP Cuff"
        )

        composeRule.setContent {
            CompositionLocalProvider(
                LocalAppLanguage provides AppLanguage.EN,
                LocalAppStrings provides stringsFor(AppLanguage.EN)
            ) {
                RenokoTheme(appearanceMode = AppearanceMode.LIGHT) {
                    VitalsScreen(
                        uiState = sampleUiState(),
                        smartwatchState = SmartwatchSyncUiState(
                            status = HealthConnectStatus(
                                availability = HealthConnectAvailability.AVAILABLE,
                                grantedPermissions = HealthConnectManager.REQUIRED_PERMISSIONS
                            )
                        ),
                        bleWatchState = cuffBleState,
                        onAskRenoko = {},
                        onAddBloodPressure = { _, _, _, _ -> },
                        onAddSingleVital = { _, _, _, _ -> }
                    )
                }
            }
        }
        composeRule.waitForIdle()

        // Live BP cuff card renders 122/78 prominently on VitalsScreen
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("ble_live_hr_card"))
        composeRule.onNodeWithTag("ble_live_bp_value").assertIsDisplayed()
        composeRule.onNodeWithText("122/78").assertIsDisplayed()

        // Open Smartwatches & devices hub -> expand setup guides -> filter to BP cuffs -> OMRON Connect visible
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("vitals_connect_watch_row"))
        composeRule.onNodeWithTag("vitals_connect_watch_row").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("BP cuffs & smartwatch setup guides").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("guide_filter_cuffs").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("OMRON Connect").performScrollTo().assertIsDisplayed()

        // Bluetooth tab shows both the OMRON BP cuff and Galaxy Watch6
        composeRule.onNodeWithText("Bluetooth").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ble_device_row_11:22:33:44:55:66").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ble_device_row_AA:11:22:33:44:55").performScrollTo().assertIsDisplayed()
    }
}
