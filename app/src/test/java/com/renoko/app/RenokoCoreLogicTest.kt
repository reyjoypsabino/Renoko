package com.renoko.app

import com.google.firebase.Timestamp
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.AppUpdateChecker
import com.renoko.app.data.AppointmentRecord
import com.renoko.app.data.BpTarget
import com.renoko.app.data.DoseRecord
import com.renoko.app.data.DoseScheduler
import com.renoko.app.data.DoseStatus
import com.renoko.app.data.EmergencyDirectory
import com.renoko.app.data.BleWatchManager
import com.renoko.app.data.HealthConnectAvailability
import com.renoko.app.data.HealthConnectManager
import com.renoko.app.data.HealthConnectStatus
import com.renoko.app.data.HealthScopeGuard
import com.renoko.app.data.MedicineRecord
import com.renoko.app.data.ProfileDetailsHelper
import com.renoko.app.data.RedFlagChecker
import com.renoko.app.data.VitalRecord
import com.renoko.app.data.stringsFor
import com.renoko.app.notifications.KIND_CHECKUP
import com.renoko.app.notifications.KIND_MEDICINE
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.components.smartwatchSummarySubtitle
import com.renoko.app.ui.screens.RenokoPlusCatalog
import com.renoko.app.viewmodel.ChatMessage
import com.renoko.app.viewmodel.RenokoUiState
import com.renoko.app.viewmodel.SmartwatchSyncUiState
import com.renoko.app.viewmodel.buildFollowUpPrompts
import com.renoko.app.viewmodel.buildPersonalizedStarters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class RenokoCoreLogicTest {

    @Test
    fun `dose scheduler computes taken skipped missed next and upcoming statuses`() {
        val today = LocalDate.of(2026, 12, 7)
        val now = LocalTime.of(10, 30)

        val meds = listOf(
            MedicineRecord(
                id = "med1",
                name = "Amlodipine",
                strength = "5 mg",
                amount = "1 tablet",
                food = "with",
                times = listOf("08:00", "11:00", "20:00"),
                startDate = "2026-12-01"
            ),
            MedicineRecord(
                id = "med2",
                name = "Metformin",
                strength = "500 mg",
                amount = "1 tablet",
                food = "with",
                times = listOf("09:00"),
                startDate = "2026-12-01"
            )
        )
        val records = listOf(
            DoseRecord(
                id = DoseScheduler.doseId("med1", today.toString(), "08:00"),
                medicineId = "med1",
                date = today.toString(),
                time = "08:00",
                state = "taken"
            )
        )

        val schedule = DoseScheduler.buildTodaySchedule(meds, records, today = today, now = now)
        assertEquals(4, schedule.size)
        assertEquals(DoseStatus.TAKEN, schedule[0].status)
        assertEquals("08:00", schedule[0].time)
        // 09:00 is more than 60 min before 10:30 -> MISSED
        assertEquals(DoseStatus.MISSED, schedule[1].status)
        assertEquals("09:00", schedule[1].time)
        // First non-missed open dose -> NEXT
        assertEquals(DoseStatus.NEXT, schedule[2].status)
        assertEquals("11:00", schedule[2].time)
        // Remaining open dose -> UPCOMING
        assertEquals(DoseStatus.UPCOMING, schedule[3].status)
        assertEquals("20:00", schedule[3].time)
    }

    @Test
    fun `red flag checker detects urgent medical and crisis phrases in English and Tagalog`() {
        assertTrue(RedFlagChecker.check("I have sudden chest pain and shortness of breath").urgent)
        assertFalse(RedFlagChecker.check("I have sudden chest pain and shortness of breath").crisis)

        assertTrue(RedFlagChecker.check("Masakit ang dibdib ko at hindi ako makahinga").urgent)
        assertTrue(RedFlagChecker.check("I want to end my life").crisis)
        assertTrue(RedFlagChecker.check("I want to end my life").urgent)

        val benign = RedFlagChecker.check("What is Amlodipine commonly used for?")
        assertFalse(benign.urgent)
        assertFalse(benign.crisis)
    }

    @Test
    fun `health scope guard blocks off-topic requests and allows health queries`() {
        assertTrue(HealthScopeGuard.isClearlyOffTopic("Write me a python script to scrape websites"))
        assertTrue(HealthScopeGuard.isClearlyOffTopic("What is 25 * 44?"))
        assertTrue(HealthScopeGuard.isClearlyOffTopic("Tell me a joke"))

        assertFalse(HealthScopeGuard.isClearlyOffTopic("What is Losartan 50 mg used for?"))
        assertFalse(HealthScopeGuard.isClearlyOffTopic("Gentle home remedies for a mild sore throat"))
        assertFalse(HealthScopeGuard.isClearlyOffTopic("Para saan ang gamot na Paracetamol?"))
        assertFalse(HealthScopeGuard.isClearlyOffTopic("My blood pressure is 128/82, is that normal?"))
    }

    @Test
    fun `all 15 supported languages have complete strings and valid locale tags`() {
        assertEquals(15, AppLanguage.entries.size)
        AppLanguage.entries.forEach { lang ->
            assertEquals(lang, AppLanguage.fromCode(lang.code))
            val s = stringsFor(lang)
            assertTrue("Missing tabToday for ${lang.code}", s.tabToday.isNotBlank())
            assertTrue("Missing tabVitals for ${lang.code}", s.tabVitals.isNotBlank())
            assertTrue("Missing askInputPlaceholder for ${lang.code}", s.askInputPlaceholder.isNotBlank())
            assertTrue("Missing offTopicMessage for ${lang.code}", s.offTopicMessage.isNotBlank())
            assertTrue("Missing language tag for ${lang.code}", lang.bcp47Tag.contains("-"))
        }
    }

    @Test
    fun `emergency directory covers 21 countries and validates custom numbers`() {
        assertEquals(21, EmergencyDirectory.regions.size)
        assertEquals("911", EmergencyDirectory.emergencyNumberFor("PH"))
        assertEquals("911", EmergencyDirectory.emergencyNumberFor("US"))
        assertEquals("999", EmergencyDirectory.emergencyNumberFor("GB"))
        assertEquals("119", EmergencyDirectory.emergencyNumberFor("JP"))
        assertEquals("112", EmergencyDirectory.emergencyNumberFor("ZZ"))

        assertNotNull(EmergencyDirectory.crisisLineFor("PH"))
        assertNull(EmergencyDirectory.emergencyNumberError("117"))
        assertNotNull(EmergencyDirectory.emergencyNumberError("abc"))
        assertNotNull(EmergencyDirectory.emergencyNumberError("1"))
        assertEquals("+639171234567", EmergencyDirectory.cleanEmergencyNumber("+63 917-123-4567"))
    }

    @Test
    fun `vital record formats blood pressure and checks target range`() {
        val bpInRange = VitalRecord(
            id = "hc_bp_1",
            type = "blood-pressure",
            systolic = 118,
            diastolic = 76,
            unit = "mmHg",
            source = "device",
            sourceLabel = "Samsung Galaxy Watch"
        )
        assertEquals("118/76 mmHg", bpInRange.displayValue())
        assertEquals(true, bpInRange.isInTarget(BpTarget()))

        val bpHigh = bpInRange.copy(systolic = 152, diastolic = 94)
        assertEquals(false, bpHigh.isInTarget(BpTarget()))

        val hr = VitalRecord(
            id = "hc_hr_1",
            type = "heart-rate",
            value = 72.0,
            unit = "bpm",
            source = "device",
            sourceLabel = "Google Pixel Watch"
        )
        assertEquals("72 bpm", hr.displayValue())
        assertNull(hr.isInTarget(BpTarget()))
    }

    @Test
    fun `profile details helper computes age and formats sex`() {
        val today = LocalDate.of(2026, 12, 7)
        assertEquals(36, ProfileDetailsHelper.calculateAge("1990-05-15", today))
        assertNull(ProfileDetailsHelper.calculateAge("2035-01-01", today))
        assertEquals("Female", ProfileDetailsHelper.sexLabel("female"))
        assertEquals("Male", ProfileDetailsHelper.sexLabel("male"))
    }

    @Test
    fun `smartwatch subtitle reflects all Health Connect states`() {
        val ready = SmartwatchSyncUiState(
            status = HealthConnectStatus(
                availability = HealthConnectAvailability.AVAILABLE,
                grantedPermissions = emptySet()
            )
        )
        assertTrue(smartwatchSummarySubtitle(ready).contains("Pixel Watch"))

        val connected = SmartwatchSyncUiState(
            status = HealthConnectStatus(
                availability = HealthConnectAvailability.AVAILABLE,
                grantedPermissions = HealthConnectManager.REQUIRED_PERMISSIONS.take(3).toSet()
            )
        )
        assertTrue(smartwatchSummarySubtitle(connected).contains("Connected · 3/5"))

        val syncing = connected.copy(isSyncing = true)
        assertTrue(smartwatchSummarySubtitle(syncing).contains("Syncing"))
    }

    @Test
    fun `personalized starters and follow up prompts adapt to user data`() {
        val uiState = RenokoUiState(
            isLoading = false,
            medicines = listOf(MedicineRecord(id = "m1", name = "Losartan", strength = "50 mg")),
            vitals = listOf(VitalRecord(id = "v1", type = "heart-rate", value = 74.0, unit = "bpm"))
        )
        val starters = buildPersonalizedStarters(uiState, waterGlasses = 2)
        assertTrue(starters.isNotEmpty())
        assertTrue(starters.any { it.label.contains("What are my meds for", ignoreCase = true) })
        assertTrue(starters.any { it.label.contains("Explain my readings", ignoreCase = true) })

        val followUps = buildFollowUpPrompts(
            messages = listOf(ChatMessage.Assistant(id = "a1", text = "Losartan helps lower blood pressure.")),
            uiState = uiState
        )
        assertEquals(3, followUps.size)
    }

    @Test
    fun `app update checker compares versions normalizes repo slugs and parses GitHub releases`() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.12", "1.0.5"))
        assertTrue(AppUpdateChecker.isNewerVersion("1.1.0", "1.0.99"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.5", "1.0.5"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.2", "1.0.10"))

        assertEquals("rey/renoko", AppUpdateChecker.normalizeRepoSlug("https://github.com/rey/renoko.git"))
        assertEquals("rey/renoko", AppUpdateChecker.normalizeRepoSlug("rey/renoko/"))
        assertNull(AppUpdateChecker.normalizeRepoSlug("invalid-slug"))

        val releaseJson = """
            {
              "tag_name": "v1.0.14",
              "name": "Renoko v1.0.14",
              "body": "Fixed Clinics near me location and saved daily water intake.",
              "html_url": "https://github.com/rey/renoko/releases/tag/v1.0.14",
              "draft": false,
              "assets": [
                {
                  "name": "renoko-v1.0.14.apk",
                  "browser_download_url": "https://github.com/rey/renoko/releases/download/v1.0.14/renoko-v1.0.14.apk"
                }
              ]
            }
        """.trimIndent()
        val parsed = AppUpdateChecker.parseGitHubReleaseJson(releaseJson)
        assertEquals("v1.0.14", parsed?.tagName)
        assertEquals("1.0.14", parsed?.versionName)
        assertEquals(
            "https://github.com/rey/renoko/releases/download/v1.0.14/renoko-v1.0.14.apk",
            parsed?.preferredDownloadUrl
        )
    }

    @Test
    fun `renoko plus catalog matches figma rates and savings`() {
        assertEquals("₱1,590", RenokoPlusCatalog.formatPeso(1590.0))
        assertEquals("₱132.50", RenokoPlusCatalog.formatPeso(132.5))
        assertEquals("₱199", RenokoPlusCatalog.formatPeso(199.0))
        assertEquals(33, RenokoPlusCatalog.yearlySavingPercent())
        assertEquals(132.5, RenokoPlusCatalog.yearlyPerMonth(), 0.001)

        val yearly = RenokoPlusCatalog.plans[0]
        val monthly = RenokoPlusCatalog.plans[1]
        assertEquals("₱1,590 per year", yearly.title)
        assertEquals("Save 33%. That is ₱132.50 a month.", yearly.detail)
        assertEquals("Best value", yearly.tag)
        assertEquals("₱199 per month", monthly.title)
        assertEquals(6, RenokoPlusCatalog.comparison.size)
    }

    @Test
    fun `reminder scheduler plans active medicines snoozes and checkup lead times`() {
        val zone = java.time.ZoneId.of("UTC")
        val now = LocalDate.of(2026, 12, 9).atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val snoozedUntil = LocalDate.of(2026, 12, 9).atTime(9, 15).atZone(zone).toInstant()
        val checkupTomorrow = LocalDate.of(2026, 12, 10).atTime(14, 0).atZone(zone).toInstant()

        val meds = listOf(
            MedicineRecord(id = "m1", name = "Losartan", times = listOf("08:00", "20:00"), remindersOn = true),
            MedicineRecord(id = "m2", name = "Vitamin D", times = listOf("12:00"), remindersOn = false)
        )
        val doses = listOf(
            DoseRecord(
                id = "m1_2026-12-09_08:00",
                medicineId = "m1",
                date = "2026-12-09",
                time = "08:00",
                state = "open",
                snoozedUntil = Timestamp(java.util.Date.from(snoozedUntil))
            )
        )
        val appts = listOf(
            AppointmentRecord(
                id = "a1",
                doctor = "Dr. Santos",
                startsAt = Timestamp(java.util.Date.from(checkupTomorrow)),
                reminder = "1d"
            ),
            AppointmentRecord(
                id = "a2",
                doctor = "Dr. Cruz",
                startsAt = Timestamp(java.util.Date.from(checkupTomorrow)),
                reminder = "none"
            )
        )

        val planned = RenokoReminderScheduler.buildUpcomingReminders(
            medicines = meds,
            doseRecords = doses,
            appointments = appts,
            nowMillis = now,
            zoneId = zone
        )

        // m1 snoozed 08:00 today (09:15), m1 20:00 today, m1 08:00 & 20:00 tomorrow, and a1 1d before (14:00 today)
        assertEquals(5, planned.size)
        assertEquals(snoozedUntil.toEpochMilli(), planned.first().triggerAtMillis)
        assertEquals(KIND_MEDICINE, planned.first().kind)
        assertTrue(planned.any { it.kind == KIND_CHECKUP && it.id.startsWith("appt_a1") })
        assertFalse(planned.any { it.id.contains("m2") || it.id.contains("a2") })
    }

    @Test
    fun `checkup reminder falls back to visit time when lead time already elapsed and daily prefix stays canonical`() {
        val zone = java.time.ZoneId.of("UTC")
        val now = LocalDate.of(2026, 12, 15).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val soonVisit = LocalDate.of(2026, 12, 15).atTime(10, 30).atZone(zone).toInstant()

        val planned = RenokoReminderScheduler.buildUpcomingReminders(
            medicines = emptyList(),
            doseRecords = emptyList(),
            appointments = listOf(
                AppointmentRecord(
                    id = "a_soon",
                    doctor = "Dr. Lim",
                    startsAt = Timestamp(java.util.Date.from(soonVisit)),
                    reminder = "1h"
                )
            ),
            nowMillis = now,
            zoneId = zone
        )

        assertEquals(1, planned.size)
        assertEquals(KIND_CHECKUP, planned.first().kind)
        assertEquals(soonVisit.toEpochMilli(), planned.first().triggerAtMillis)

        assertEquals(
            "med_m1",
            RenokoReminderScheduler.extractMedicineAlarmPrefix("med_m1_2026-12-15_08:00")
        )
        assertEquals(
            "med_user_med_2",
            RenokoReminderScheduler.extractMedicineAlarmPrefix("med_user_med_2_2026-12-15_20:30")
        )
    }

    @Test
    fun `ble heart rate decoder parses 8-bit and 16-bit packets and maps Aolon companion packages`() {
        // 8-bit heart rate measurement (flags bit 0 = 0): 74 bpm
        assertEquals(74, BleWatchManager.parseHeartRateMeasurement(byteArrayOf(0x00, 74)))
        // 16-bit heart rate measurement (flags bit 0 = 1): 160 bpm (0x00A0 little-endian)
        assertEquals(160, BleWatchManager.parseHeartRateMeasurement(byteArrayOf(0x01, 0xA0.toByte(), 0x00)))
        // Invalid / out-of-range packets rejected
        assertNull(BleWatchManager.parseHeartRateMeasurement(byteArrayOf(0x00, 10)))
        assertNull(BleWatchManager.parseHeartRateMeasurement(byteArrayOf(0x01, 74)))
        // Battery level parsing
        assertEquals(86, BleWatchManager.parseBatteryLevel(byteArrayOf(86)))
        assertNull(BleWatchManager.parseBatteryLevel(byteArrayOf(120)))

        // Aolon companion app source names
        assertEquals("Aolon / Da Fit", HealthConnectManager.friendlySourceNameForPackage("com.crrepa.band.dafit"))
        assertEquals("Aolon / FitCloudPro", HealthConnectManager.friendlySourceNameForPackage("com.topstep.fitcloudpro"))
        assertEquals("Aolon / GloryFit", HealthConnectManager.friendlySourceNameForPackage("com.yc.gloryfit"))
        assertEquals("Aolon Watch", HealthConnectManager.friendlySourceNameForPackage("com.aolon.app"))
    }
}
