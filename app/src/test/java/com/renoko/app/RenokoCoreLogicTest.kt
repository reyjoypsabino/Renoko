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
import com.renoko.app.data.BleDeviceCategory
import com.renoko.app.data.BleMeasurementType
import com.renoko.app.data.BleWatchManager
import com.renoko.app.data.CompanionDeviceCategory
import com.renoko.app.data.CrrepaVitalPacket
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

    @Test
    fun `ble multi-vital decoders parse standard PLX SpO2 BP Weight and Aolon Crrepa packets`() {
        // Bluetooth SIG Pulse Oximeter (0x2A5F): flags=0x00, SpO2=98 (SFLOAT 0x0062), Pulse=72 (SFLOAT 0x0048)
        val plx = BleWatchManager.parsePulseOximeterMeasurement(
            byteArrayOf(0x00, 0x62, 0x00, 0x48, 0x00)
        )
        assertNotNull(plx)
        assertEquals(98.0, plx!!.spo2Percent, 0.01)
        assertEquals(72, plx.pulseBpm)

        // Bluetooth SIG Blood Pressure (0x2A35): flags=0x04 (mmHg + pulse), sys=122, dia=78, map=93, pulse=70
        val bp = BleWatchManager.parseBloodPressureMeasurement(
            byteArrayOf(
                0x04,
                122.toByte(), 0x00,
                78.toByte(), 0x00,
                93.toByte(), 0x00,
                70.toByte(), 0x00
            )
        )
        assertNotNull(bp)
        assertEquals(122, bp!!.systolic)
        assertEquals(78, bp.diastolic)
        assertEquals(70, bp.pulseBpm)

        // Bluetooth SIG Weight Scale (0x2A9D): flags=0x00 (SI 0.005 kg), raw=13600 (0x3520) -> 68.0 kg
        val weight = BleWatchManager.parseWeightMeasurement(
            byteArrayOf(0x00, 0x20, 0x35)
        )
        assertNotNull(weight)
        assertEquals(68.0, weight!!, 0.01)

        // Aolon / Da Fit / Crrepa command builder & response packets
        val startSpo2Cmd = BleWatchManager.buildCrrepaMeasureCommand(BleMeasurementType.SPO2, start = true)
        assertEquals(6, startSpo2Cmd.size)
        assertEquals(0xFE, startSpo2Cmd[0].toInt() and 0xFF)
        assertEquals(0xEA, startSpo2Cmd[1].toInt() and 0xFF)
        assertEquals(0x6B, startSpo2Cmd[4].toInt() and 0xFF)
        assertEquals(0x00, startSpo2Cmd[5].toInt() and 0xFF)

        val spo2Packet = BleWatchManager.parseCrrepaPacket(
            byteArrayOf(0xFE.toByte(), 0xEA.toByte(), 0x10, 0x06, 0x6B, 98.toByte())
        )
        assertEquals(CrrepaVitalPacket.BloodOxygen(98.0), spo2Packet)

        // Zero / measuring sentinel packet should be ignored
        assertNull(
            BleWatchManager.parseCrrepaPacket(
                byteArrayOf(0xFE.toByte(), 0xEA.toByte(), 0x10, 0x06, 0x6B, 0x00)
            )
        )

        val bpPacket = BleWatchManager.parseCrrepaPacket(
            byteArrayOf(0xFE.toByte(), 0xEA.toByte(), 0x10, 0x07, 0x68, 118.toByte(), 76.toByte())
        )
        assertEquals(CrrepaVitalPacket.BloodPressure(118, 76), bpPacket)

        val hrPacket = BleWatchManager.parseCrrepaPacket(
            byteArrayOf(0xFE.toByte(), 0xEA.toByte(), 0x10, 0x06, 0x6F, 75.toByte())
        )
        assertEquals(CrrepaVitalPacket.HeartRate(75), hrPacket)

        // Health Connect SpO2 percentage normalization (standard 0..100 and fractional 0.5..1.0)
        assertEquals(98.0, HealthConnectManager.normalizeSpO2Percentage(98.0)!!, 0.01)
        assertEquals(97.5, HealthConnectManager.normalizeSpO2Percentage(0.975)!!, 0.01)
        assertNull(HealthConnectManager.normalizeSpO2Percentage(12.0))
    }

    @Test
    fun `prescription completion detects consumed pills expired end date and final-day taken doses`() {
        val today = LocalDate.of(2026, 12, 15)

        val consumedMeds = MedicineRecord(
            id = "m_amlo",
            name = "Amlodipine",
            strength = "5 mg",
            amount = "1 tablet",
            times = listOf("08:00"),
            pillsLeft = 0
        )
        assertTrue(consumedMeds.isCourseCompleted(emptyList(), today))
        assertEquals("All prescribed doses consumed", consumedMeds.completionReason(emptyList(), today))

        val expiredCourse = MedicineRecord(
            id = "m_amox",
            name = "Amoxicillin",
            strength = "500 mg",
            amount = "2 capsules",
            times = listOf("08:00", "20:00"),
            startDate = "2026-12-01",
            endDate = "2026-12-10",
            pillsLeft = 4
        )
        assertEquals(2, expiredCourse.doseUnitCount())
        assertTrue(expiredCourse.isCourseCompleted(emptyList(), today))
        assertEquals("Prescribed course completed", expiredCourse.completionReason(emptyList(), today))

        val lastDayMed = MedicineRecord(
            id = "m_last",
            name = "Losartan",
            strength = "50 mg",
            times = listOf("08:00"),
            startDate = "2026-12-01",
            endDate = "2026-12-15",
            pillsLeft = 1
        )
        assertFalse(lastDayMed.isCourseCompleted(emptyList(), today))
        val takenToday = listOf(
            DoseRecord(
                id = DoseScheduler.doseId("m_last", today.toString(), "08:00"),
                medicineId = "m_last",
                date = today.toString(),
                time = "08:00",
                state = "taken"
            )
        )
        assertTrue(lastDayMed.isCourseCompleted(takenToday, today))
        assertEquals("Prescribed course completed", lastDayMed.completionReason(takenToday, today))

        // DoseScheduler omits open upcoming slots when pillsLeft == 0 while retaining today's taken dose
        val amloTwiceDaily = consumedMeds.copy(times = listOf("08:00", "20:00"))
        val amloTakenMorning = listOf(
            DoseRecord(
                id = DoseScheduler.doseId("m_amlo", today.toString(), "08:00"),
                medicineId = "m_amlo",
                date = today.toString(),
                time = "08:00",
                state = "taken"
            )
        )
        val schedule = DoseScheduler.buildTodaySchedule(
            medicines = listOf(amloTwiceDaily),
            records = amloTakenMorning,
            today = today,
            now = LocalTime.of(10, 0)
        )
        assertEquals(1, schedule.size)
        assertEquals(DoseStatus.TAKEN, schedule.first().status)
    }

    @Test
    fun `reminder scheduler skips completed prescriptions and past check-ups`() {
        val zone = java.time.ZoneId.of("UTC")
        val now = LocalDate.of(2026, 12, 15).atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
        val pastVisit = LocalDate.of(2026, 12, 14).atTime(9, 0).atZone(zone).toInstant()
        val futureVisit = LocalDate.of(2026, 12, 17).atTime(15, 0).atZone(zone).toInstant()

        val pastAppt = AppointmentRecord(
            id = "a_past",
            doctor = "Dr. Reyes",
            startsAt = Timestamp(java.util.Date.from(pastVisit)),
            reminder = "1d"
        )
        val futureAppt = AppointmentRecord(
            id = "a_future",
            doctor = "Dr. Santos",
            startsAt = Timestamp(java.util.Date.from(futureVisit)),
            reminder = "1d"
        )
        assertTrue(pastAppt.isPast(now))
        assertFalse(futureAppt.isPast(now))

        val completedByPills = MedicineRecord(
            id = "m_done_pills",
            name = "Amlodipine",
            times = listOf("20:00"),
            remindersOn = true,
            pillsLeft = 0
        )
        val completedByDate = MedicineRecord(
            id = "m_done_date",
            name = "Amoxicillin",
            times = listOf("20:00"),
            remindersOn = true,
            startDate = "2026-12-01",
            endDate = "2026-12-12"
        )
        val activeMed = MedicineRecord(
            id = "m_active",
            name = "Metformin",
            times = listOf("20:00"),
            remindersOn = true,
            pillsLeft = 10
        )

        val planned = RenokoReminderScheduler.buildUpcomingReminders(
            medicines = listOf(completedByPills, completedByDate, activeMed),
            doseRecords = emptyList(),
            appointments = listOf(pastAppt, futureAppt),
            nowMillis = now,
            zoneId = zone
        )

        assertFalse(planned.any { it.id.contains("m_done_pills") || it.id.contains("m_done_date") })
        assertFalse(planned.any { it.id.contains("a_past") })
        assertTrue(planned.any { it.id.contains("m_active") })
        assertTrue(planned.any { it.id.contains("a_future") })
    }

    @Test
    fun `ble classifier and companion guides cover BP cuffs scales glucometers and all major smartwatches`() {
        // Blood pressure cuffs by service UUID and by brand/model name
        assertEquals(
            BleDeviceCategory.BP_CUFF,
            BleWatchManager.classifyBleDevice("OMRON HEM-7156T", listOf(BleWatchManager.BLOOD_PRESSURE_SERVICE_UUID))
        )
        assertEquals(
            BleDeviceCategory.BP_CUFF,
            BleWatchManager.classifyBleDevice("Beurer BM57")
        )
        assertEquals(
            BleDeviceCategory.BP_CUFF,
            BleWatchManager.classifyBleDevice("Microlife BP B3")
        )
        assertEquals(
            BleDeviceCategory.PULSE_OXIMETER,
            BleWatchManager.classifyBleDevice("Jumper JPD-500F Oximeter")
        )
        assertEquals(
            BleDeviceCategory.WEIGHT_SCALE,
            BleWatchManager.classifyBleDevice("RENPHO Smart Scale")
        )
        assertEquals(
            BleDeviceCategory.GLUCOMETER,
            BleWatchManager.classifyBleDevice("Accu-Chek Guide")
        )
        assertEquals(
            BleDeviceCategory.SMARTWATCH,
            BleWatchManager.classifyBleDevice("Galaxy Watch6")
        )
        assertEquals(
            BleDeviceCategory.SMARTWATCH,
            BleWatchManager.classifyBleDevice("Garmin Venu 3")
        )

        // Bluetooth SIG Glucose Measurement (0x2A18): flags=0x02 (concentration present, kg/L), SFLOAT 105 * 10^-5 kg/L = 105.0 mg/dL
        // SFLOAT mantissa=105 (0x069), exponent=-5 (0xB -> 1011b): 0xB069 -> low=0x69, high=0xB0
        val glucosePacket = byteArrayOf(
            0x02, // flags
            0x01, 0x00, // seq
            0xEA.toByte(), 0x07, 0x0C, 0x0F, 0x08, 0x1E, 0x00, // base time (7 bytes)
            0x69, 0xB0.toByte() // 105e-5 kg/L = 105 mg/dL
        )
        assertEquals(105.0, BleWatchManager.parseGlucoseMeasurement(glucosePacket)!!, 0.1)

        // Health Connect guides include both BP cuffs and major smartwatches (not just Aolon)
        val cuffGuides = HealthConnectManager.WATCH_COMPANION_GUIDES.filter { it.category == CompanionDeviceCategory.BP_CUFF }
        val watchGuides = HealthConnectManager.WATCH_COMPANION_GUIDES.filter { it.category == CompanionDeviceCategory.SMARTWATCH }
        assertTrue(cuffGuides.any { it.id == "omron" })
        assertTrue(cuffGuides.any { it.id == "withings" })
        assertTrue(cuffGuides.any { it.id == "beurer_microlife" })
        assertTrue(watchGuides.any { it.id == "samsung_health" })
        assertTrue(watchGuides.any { it.id == "fitbit_pixel" })
        assertTrue(watchGuides.any { it.id == "garmin" })
        assertTrue(watchGuides.any { it.id == "dafit" })
    }
}
