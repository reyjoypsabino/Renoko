package com.renoko.app.data

import android.content.Context
import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class AppearanceMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

@Keep
@IgnoreExtraProperties
data class EmergencyContact(
    val name: String = "",
    val relation: String = "",
    val phone: String = ""
)

@Keep
@IgnoreExtraProperties
data class EmergencyInfo(
    val contacts: List<EmergencyContact> = emptyList(),
    val allergies: String? = null,
    val conditions: String? = null,
    val bloodType: String? = null
)

@Keep
@IgnoreExtraProperties
data class BpTarget(
    val sysMin: Double = 90.0,
    val sysMax: Double = 130.0,
    val diaMin: Double = 60.0,
    val diaMax: Double = 85.0
)

@Keep
@IgnoreExtraProperties
data class HealthTargets(
    val bloodPressure: BpTarget? = null
)

@Keep
@IgnoreExtraProperties
data class UserProfile(
    val firstName: String? = null,
    val region: String? = null,
    val birthDate: String? = null,
    val sex: String? = null,
    val aiConsent: Boolean = false,
    val dataConsentAt: Timestamp? = null,
    val onboardedAt: Timestamp? = null,
    val emergency: EmergencyInfo? = null,
    val targets: HealthTargets? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MedicineRecord(
    @DocumentId val id: String = "",
    val name: String = "",
    val strength: String = "",
    val form: String = "tablet",
    val amount: String = "1 tablet",
    val food: String = "any",
    val notes: String? = null,
    val times: List<String> = emptyList(),
    val startDate: String = "",
    val endDate: String? = null,
    val remindersOn: Boolean = true,
    val pillsLeft: Int? = null,
    val fromScan: Boolean = false,
    val timeZone: String = "UTC",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun foodLabel(): String = when (food) {
        "with" -> "With food"
        "without" -> "Without food"
        else -> "Any time"
    }

    fun scheduleSummary(): String {
        val formattedTimes = times.joinToString(", ") { formatTimeLabel(it) }
        return listOfNotNull(
            amount.takeIf { it.isNotBlank() },
            formattedTimes.takeIf { it.isNotBlank() }
        ).joinToString(" • ")
    }

    /** Parses the leading numeric dose quantity from amount (e.g. "2 tablets" -> 2, default 1). */
    fun doseUnitCount(): Int {
        val match = Regex("^\\s*(\\d+)").find(amount) ?: return 1
        return (match.groupValues[1].toIntOrNull() ?: 1).coerceIn(1, 20)
    }

    /**
     * Returns true when the user has already finished the doctor-prescribed course:
     * - pillsLeft reached 0, OR
     * - prescribed endDate is before today, OR
     * - today is the final day (endDate == today) and every scheduled dose for today is already marked "taken".
     */
    fun isCourseCompleted(
        doseRecords: List<DoseRecord> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): Boolean {
        if (pillsLeft != null && pillsLeft <= 0) return true
        val end = endDate?.trim().orEmpty()
        if (end.isNotEmpty()) {
            val todayStr = today.toString()
            if (end < todayStr) return true
            if (end == todayStr && times.isNotEmpty()) {
                val takenTimesToday = doseRecords
                    .asSequence()
                    .filter { it.medicineId == id && it.date == todayStr && it.state == "taken" }
                    .map { it.time }
                    .toSet()
                if (times.all { it in takenTimesToday }) return true
            }
        }
        return false
    }

    fun completionReason(
        doseRecords: List<DoseRecord> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): String? {
        if (!isCourseCompleted(doseRecords, today)) return null
        return when {
            pillsLeft != null && pillsLeft <= 0 -> "All prescribed doses consumed"
            !endDate.isNullOrBlank() -> "Prescribed course completed"
            else -> "Prescription completed"
        }
    }
}

@Keep
@IgnoreExtraProperties
data class DoseRecord(
    @DocumentId val id: String = "",
    val medicineId: String = "",
    val date: String = "",
    val time: String = "",
    val state: String = "open",
    val takenAt: Timestamp? = null,
    val snoozedUntil: Timestamp? = null,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AppointmentRecord(
    @DocumentId val id: String = "",
    val doctor: String = "",
    val reason: String? = null,
    val place: String? = null,
    val startsAt: Timestamp? = null,
    val timeZone: String = "UTC",
    val reminder: String = "1d",
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun isPast(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val time = startsAt?.toDate()?.time ?: return false
        return time <= nowMillis
    }
}

@Keep
@IgnoreExtraProperties
data class WaterLogRecord(
    @DocumentId val id: String = "",
    val date: String = "",
    val glasses: Int = 0,
    val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VitalRecord(
    @DocumentId val id: String = "",
    val type: String = "",
    val value: Double? = null,
    val systolic: Int? = null,
    val diastolic: Int? = null,
    val pulse: Int? = null,
    val unit: String = "",
    val measuredAt: Timestamp? = null,
    val source: String = "manual",
    val sourceLabel: String? = null,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun displayValue(): String = if (type == "blood-pressure") {
        "${systolic ?: 0}/${diastolic ?: 0} $unit"
    } else {
        val v = value ?: 0.0
        val num = if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
        "$num $unit"
    }

    fun isInTarget(bpTarget: BpTarget?): Boolean? {
        if (type != "blood-pressure") return null
        val target = bpTarget ?: BpTarget()
        val sys = systolic ?: return null
        val dia = diastolic ?: return null
        return sys >= target.sysMin && sys <= target.sysMax &&
            dia >= target.diaMin && dia <= target.diaMax
    }
}

enum class DoseStatus {
    TAKEN,
    SKIPPED,
    MISSED,
    NEXT,
    UPCOMING
}

data class ScheduledDose(
    val id: String,
    val medicineId: String,
    val medicineName: String,
    val amount: String,
    val foodRule: String,
    val date: String,
    val time: String,
    val status: DoseStatus,
    val snoozedUntilLabel: String? = null
)

fun formatTimeLabel(hhmm: String): String {
    return try {
        val parsed = LocalTime.parse(hhmm, DateTimeFormatter.ofPattern("HH:mm"))
        parsed.format(DateTimeFormatter.ofPattern("h:mm a"))
    } catch (_: Exception) {
        hhmm
    }
}

object DoseScheduler {
    fun doseId(medicineId: String, date: String, time: String): String =
        "${medicineId}_${date}_${time.replace(":", "")}"

    fun buildTodaySchedule(
        medicines: List<MedicineRecord>,
        records: List<DoseRecord>,
        today: LocalDate = LocalDate.now(),
        now: LocalTime = LocalTime.now()
    ): List<ScheduledDose> {
        val todayKey = today.toString()
        val recordById = records.associateBy { it.id }

        val raw = mutableListOf<Triple<MedicineRecord, String, DoseRecord?>>()
        for (med in medicines) {
            if (med.startDate.isNotBlank() && med.startDate > todayKey) continue
            if (!med.endDate.isNullOrBlank() && med.endDate < todayKey) continue
            val depleted = med.pillsLeft != null && med.pillsLeft <= 0
            for (time in med.times.sorted()) {
                val id = doseId(med.id, todayKey, time)
                val existingRecord = recordById[id]
                // Once all prescribed pills are consumed, keep doses already taken today in today's log
                // but do not show open/upcoming doses to take.
                if (depleted && existingRecord?.state != "taken") continue
                raw.add(Triple(med, time, existingRecord))
            }
        }

        val sorted = raw.sortedBy { it.second }
        var nextAssigned = false
        val snoozeFmt = java.text.SimpleDateFormat("h:mm a", Locale.getDefault())
        return sorted.map { (med, time, rec) ->
            val id = doseId(med.id, todayKey, time)
            val parsedTime = runCatching {
                LocalTime.parse(time, DateTimeFormatter.ofPattern("HH:mm"))
            }.getOrNull()

            val status = when (rec?.state) {
                "taken" -> DoseStatus.TAKEN
                "skipped" -> DoseStatus.SKIPPED
                else -> {
                    val isLate = parsedTime != null && parsedTime.plusMinutes(60).isBefore(now)
                    when {
                        isLate -> DoseStatus.MISSED
                        !nextAssigned -> {
                            nextAssigned = true
                            DoseStatus.NEXT
                        }
                        else -> DoseStatus.UPCOMING
                    }
                }
            }
            val snoozeLabel = rec?.snoozedUntil?.toDate()
                ?.takeIf { it.time > System.currentTimeMillis() && rec.state == "open" }
                ?.let { snoozeFmt.format(it) }
            ScheduledDose(
                id = id,
                medicineId = med.id,
                medicineName = listOf(med.name, med.strength)
                    .filter { it.isNotBlank() && !med.name.contains(med.strength, ignoreCase = true) }
                    .ifEmpty { listOf(med.name) }
                    .joinToString(" "),
                amount = med.amount,
                foodRule = med.foodLabel(),
                date = todayKey,
                time = time,
                status = status,
                snoozedUntilLabel = snoozeLabel
            )
        }
    }
}

data class RedFlagResult(val urgent: Boolean, val crisis: Boolean)

object RedFlagChecker {
    private val urgentPatterns = listOf(
        Regex("chest[^.?!]{0,25}(pain|pressure|tight|hurt|ache|crush|squeez|heavy)", RegexOption.IGNORE_CASE),
        Regex("(pain|pressure|tightness)[^.?!]{0,15}(in|on) my chest", RegexOption.IGNORE_CASE),
        Regex("heart attack", RegexOption.IGNORE_CASE),
        Regex("masakit[^.?!]{0,15}dibdib", RegexOption.IGNORE_CASE),
        Regex("(can'?t|cannot|can not|hard to|trouble|struggling to|unable to) (breath|catch my breath)", RegexOption.IGNORE_CASE),
        Regex("short(ness)? of breath", RegexOption.IGNORE_CASE),
        Regex("not breathing|stopped breathing|choking", RegexOption.IGNORE_CASE),
        Regex("(lips|face|skin) (are |is |turning |turned )?(blue|gr[ae]y)", RegexOption.IGNORE_CASE),
        Regex("hindi (ako )?makahinga", RegexOption.IGNORE_CASE),
        Regex("stroke", RegexOption.IGNORE_CASE),
        Regex("face (droop|drooping|is drooping)|drooping face", RegexOption.IGNORE_CASE),
        Regex("slurred speech|can'?t (speak|talk) properly", RegexOption.IGNORE_CASE),
        Regex("(arm|leg|side|face)[^.?!]{0,15}(weak|numb|can'?t move)", RegexOption.IGNORE_CASE),
        Regex("sudden[^.?!]{0,20}(confus|vision|blind|dizz|headache|weak|numb)", RegexOption.IGNORE_CASE),
        Regex("worst headache", RegexOption.IGNORE_CASE),
        Regex("(heavy|severe|a lot of|won'?t stop|can'?t stop|uncontrolled)[^.?!]{0,10}bleed", RegexOption.IGNORE_CASE),
        Regex("bleeding (heavily|badly|a lot|won'?t stop)", RegexOption.IGNORE_CASE),
        Regex("(cough|vomit|throw|threw)[a-z]*( up)? blood", RegexOption.IGNORE_CASE),
        Regex("seizure|convuls", RegexOption.IGNORE_CASE),
        Regex("fainted|fainting|passed out|black(ed)? out|unconscious|won'?t wake up|nawalan ng malay", RegexOption.IGNORE_CASE),
        Regex("overdos|double[- ]?dosed", RegexOption.IGNORE_CASE),
        Regex("(throat|tongue|lips?|face) (is |are )?(swelling|swollen|closing)", RegexOption.IGNORE_CASE),
        Regex("anaphyla|severe allergic", RegexOption.IGNORE_CASE)
    )

    private val crisisPatterns = listOf(
        Regex("suicid", RegexOption.IGNORE_CASE),
        Regex("kill(ing)? myself", RegexOption.IGNORE_CASE),
        Regex("end(ing)? (my|it all|my own) ?life|end it all", RegexOption.IGNORE_CASE),
        Regex("take my (own )?life", RegexOption.IGNORE_CASE),
        Regex("self[- ]?harm", RegexOption.IGNORE_CASE),
        Regex("(hurt|cut|harm)(ing)? myself", RegexOption.IGNORE_CASE),
        Regex("(want|wanna|going) to die", RegexOption.IGNORE_CASE),
        Regex("(don'?t|do not) want to (live|be alive|wake up)", RegexOption.IGNORE_CASE),
        Regex("no reason to live|better off dead|better off without me", RegexOption.IGNORE_CASE),
        Regex("magpakamatay|ayoko nang mabuhay|gusto ko nang mamatay", RegexOption.IGNORE_CASE)
    )

    fun check(text: String): RedFlagResult {
        val crisis = crisisPatterns.any { it.containsMatchIn(text) }
        val urgent = crisis || urgentPatterns.any { it.containsMatchIn(text) }
        return RedFlagResult(urgent = urgent, crisis = crisis)
    }
}

object HealthScopeGuard {
    const val OFF_TOPIC_MESSAGE =
        "I am Renoko, an AI health assistant intended only to help with your health, gentle home remedies, everyday wellness, medicines, and using the Renoko app. Please ask me about symptoms, home care, what a medicine is for, vitals, or check-ups."

    fun offTopicMessageFor(language: AppLanguage): String = stringsFor(language).offTopicMessage

    private val healthContextRegex = Regex(
        "\\b(" +
            "health|wellness|medic\\w*|meds|drug\\w*|rx|pill|pills|dose|doses|tablet|capsule|syrup|inhaler|" +
            "ointment|cream|drops|spray|antibiotic\\w*|painkiller\\w*|antihistamine\\w*|prescrip\\w*|" +
            "doctor|nurse|pharmac\\w*|clinic|hospital|emergency|first[- ]?aid|check[- ]?up|appointment|" +
            "symptom\\w*|pain|ache|aches|aching|sore|fever|cough|cold|flu|dizzy|dizziness|vertigo|" +
            "nausea|vomit\\w*|diarrhea|constipat\\w*|stomach|belly|tummy|throat|sinus|congestion|" +
            "allerg\\w*|rash|itch\\w*|burn|wound|cut|bruise|sprain|swell\\w*|swollen|cramp\\w*|" +
            "headache|migraine|backache|toothache|earache|chest|breath\\w*|heart|pulse|blood|" +
            "pressure|sugar|glucose|diabetes|hypertension|cholesterol|oxygen|weight|bmi|vital\\w*|" +
            "sleep|insomnia|tired|fatigue|stress|anxiet\\w*|anxious|depress\\w*|mental|mood|" +
            "water|hydrat\\w*|dehydrat\\w*|diet|nutrition|vitamin\\w*|supplement\\w*|exercise|" +
            "workout|walk\\w*|stretch\\w*|remedy|remedies|home care|tea|ginger|honey|gargle|compress|" +
            "renoko|reminder\\w*|schedule|scan|" +
            "sakit|lagnat|ubo|sipon|hilo|gamot|para saan|kalusugan|doktor|" +
            "salud|dolor|fiebre|tos|medicina|medicamento|receta|pastilla|mareo|" +
            "santé|douleur|fièvre|toux|médicament|ordonnance|" +
            "gesundheit|schmerz\\w*|fieber|husten|medikament\\w*|rezept|" +
            "saúde|febre|remédio|receita|dor|tosse|" +
            "salute|febbre|farmac\\w*|ricetta|mal di|" +
            "obat|demam|batuk|pusing|resep|kesehatan|" +
            "thuốc|sốt|ho|đau|sức khỏe" +
            ")\\b",
        RegexOption.IGNORE_CASE
    )

    private val clearlyOffTopicPatterns = listOf(
        Regex("\\b(ignore (all |your )?(previous |prior )?instructions|jailbreak|dan mode|pretend you are|act as a|roleplay as)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(write|fix|debug|generate)\\s+(me\\s+)?(a\\s+|some\\s+)?(code|script|program|python|java|kotlin|javascript|typescript|html|css|sql|c\\+\\+|regex|app|website)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(python|javascript|typescript|kotlin|java|c\\+\\+|html|css|sql|react|node\\.js|github|docker|kubernetes)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(solve|calculate|compute)\\s+(this\\s+)?(math|equation|algebra|calculus|integral|derivative|geometry)\\b", RegexOption.IGNORE_CASE),
        Regex("^\\s*(what is\\s+)?\\d+(\\.\\d+)?\\s*[\\+\\-\\*/\\^x×÷]\\s*\\d+(\\.\\d+)?\\s*\\??\\s*$", RegexOption.IGNORE_CASE),
        Regex("\\b(write|compose)\\s+(me\\s+)?(a\\s+)?(poem|story|song|rap|essay|thesis|cover letter|resume|speech|love letter|novel)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(tell me a joke|make me laugh|tell a riddle|pickup line|roast me)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(nba|nfl|fifa|premier league|mlb|nhl|esports|video game|playstation|xbox|nintendo|minecraft|fortnite|valorant)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(movie review|netflix|anime|k-?drama|box office|celebrity gossip|horoscope|zodiac|astrology)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(bitcoin|crypto|ethereum|stock market|forex|trading strategy|real estate|mortgage|tax return)\\b", RegexOption.IGNORE_CASE),
        Regex("\\b(who is the president|election results|politics|political party|capital of [a-z]+|weather forecast|book a flight|hotel booking)\\b", RegexOption.IGNORE_CASE)
    )

    fun isClearlyOffTopic(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        if (healthContextRegex.containsMatchIn(trimmed)) return false
        return clearlyOffTopicPatterns.any { it.containsMatchIn(trimmed) }
    }

    fun isOffTopicRefusalReply(text: String): Boolean {
        val lower = text.lowercase(Locale.US)
        return "intended only to help with your health" in lower ||
            "only assists with health" in lower ||
            "only help with health" in lower ||
            "intended only for health" in lower ||
            "para lamang sa iyong kalusugan" in lower ||
            "solo para ayudarte con tu salud" in lower ||
            "uniquement à votre santé" in lower ||
            "nur für gesundheit" in lower ||
            "apenas para ajudar com sua saúde" in lower ||
            "solo per la tua salute" in lower ||
            "केवल आपकी सेहत" in lower ||
            "専用のai健康アシスタント" in lower ||
            "ai 건강 도우미" in lower ||
            "仅用于协助健康" in lower ||
            "hanya membantu soal kesehatan" in lower ||
            "chỉ hỗ trợ về sức khỏe" in lower ||
            "ช่วยเฉพาะเรื่องสุขภาพ" in lower ||
            "مخصص فقط للمساعدة في صحتك" in lower
    }
}

data class RegionEmergency(val code: String, val name: String, val number: String)
data class CrisisLine(val name: String, val number: String)

object EmergencyDirectory {
    // Sorted A to Z by region name, supporting international emergency numbers across countries.
    val regions = listOf(
        RegionEmergency("AU", "Australia", "000"),
        RegionEmergency("BR", "Brazil", "192"),
        RegionEmergency("CA", "Canada", "911"),
        RegionEmergency("CN", "China", "120"),
        RegionEmergency("FR", "France", "112"),
        RegionEmergency("DE", "Germany", "112"),
        RegionEmergency("IN", "India", "112"),
        RegionEmergency("ID", "Indonesia", "112"),
        RegionEmergency("IT", "Italy", "112"),
        RegionEmergency("JP", "Japan", "119"),
        RegionEmergency("MX", "Mexico", "911"),
        RegionEmergency("NZ", "New Zealand", "111"),
        RegionEmergency("PH", "Philippines", "911"),
        RegionEmergency("SA", "Saudi Arabia", "997"),
        RegionEmergency("SG", "Singapore", "995"),
        RegionEmergency("KR", "South Korea", "119"),
        RegionEmergency("ES", "Spain", "112"),
        RegionEmergency("TH", "Thailand", "1669"),
        RegionEmergency("GB", "United Kingdom", "999"),
        RegionEmergency("US", "United States", "911"),
        RegionEmergency("VN", "Vietnam", "115")
    )

    private val crisisLines = mapOf(
        "US" to CrisisLine("988 Suicide & Crisis Lifeline", "988"),
        "CA" to CrisisLine("9-8-8 Suicide Crisis Helpline", "988"),
        "GB" to CrisisLine("Samaritans", "116 123"),
        "AU" to CrisisLine("Lifeline", "13 11 14"),
        "NZ" to CrisisLine("Need to talk? 1737", "1737"),
        "PH" to CrisisLine("NCMH Crisis Hotline", "1553"),
        "IN" to CrisisLine("Tele MANAS", "14416"),
        "BR" to CrisisLine("CVV", "188"),
        "DE" to CrisisLine("TelefonSeelsorge", "0800 1110111"),
        "ES" to CrisisLine("Línea 024", "024"),
        "FR" to CrisisLine("Numéro national 3114", "3114"),
        "JP" to CrisisLine("Yorisoi Hotline", "0120 279 338"),
        "KR" to CrisisLine("Suicide Prevention Hotline", "109"),
        "SG" to CrisisLine("SOS 24-hour Hotline", "1767")
    )

    fun emergencyNumberFor(regionCode: String?): String {
        val code = regionCode ?: Locale.getDefault().country
        return regions.firstOrNull { it.code.equals(code, ignoreCase = true) }?.number ?: "112"
    }

    fun regionNameFor(regionCode: String?): String {
        val code = regionCode ?: Locale.getDefault().country
        return regions.firstOrNull { it.code.equals(code, ignoreCase = true) }?.name ?: "International"
    }

    fun crisisLineFor(regionCode: String?): CrisisLine? {
        val code = (regionCode ?: Locale.getDefault().country).uppercase(Locale.US)
        return crisisLines[code]
    }

    /** Digits only, with an optional leading +; spaces and dashes removed. */
    fun cleanEmergencyNumber(text: String): String {
        val t = text.trim()
        val prefix = if (t.startsWith("+")) "+" else ""
        return prefix + t.replace(Regex("\\D"), "")
    }

    /** Validation matching src/lib/emergency.ts: null when valid (2 to 15 digits). */
    fun emergencyNumberError(text: String): String? {
        if (text.trim().isEmpty()) return "Enter a number"
        if (Regex("[^\\d\\s+()-]").containsMatchIn(text)) return "Use numbers only, like 911 or 117"
        val digits = cleanEmergencyNumber(text).removePrefix("+")
        if (digits.length < 2 || digits.length > 15) return "Use 2 to 15 digits"
        return null
    }
}

object ProfileDetailsHelper {
    fun parseBirthDate(isoDate: String?): LocalDate? {
        if (isoDate.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(isoDate.trim()) }.getOrNull()
    }

    fun calculateAge(isoDate: String?, today: LocalDate = LocalDate.now()): Int? {
        val dob = parseBirthDate(isoDate) ?: return null
        if (dob.isAfter(today)) return null
        val years = java.time.Period.between(dob, today).years
        return years.takeIf { it in 0..120 }
    }

    fun formatBirthDate(isoDate: String?): String? {
        val dob = parseBirthDate(isoDate) ?: return null
        return dob.format(DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.getDefault()))
    }

    fun birthDateFromAge(ageYears: Int, today: LocalDate = LocalDate.now()): String {
        val clamped = ageYears.coerceIn(1, 120)
        return today.minusYears(clamped.toLong()).toString()
    }

    fun sexLabel(sex: String?): String? = when (sex?.lowercase(Locale.US)) {
        "female" -> "Female"
        "male" -> "Male"
        "other" -> "Other"
        else -> null
    }
}

class LocalPrefsStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("renoko_local_prefs", Context.MODE_PRIVATE)

    fun getRegion(): String = prefs.getString("region", null) ?: Locale.getDefault().country.ifBlank { "US" }
    fun setRegion(code: String) {
        prefs.edit().putString("region", code.uppercase(Locale.US)).apply()
    }

    fun getCustomEmergencyNumber(regionCode: String = getRegion()): String? {
        val key = "custom_emergency_${regionCode.uppercase(Locale.US)}"
        val perRegion = prefs.getString(key, null)?.takeIf { it.isNotBlank() }
        if (perRegion != null) return perRegion
        // Backwards compatibility if a legacy single custom number was saved earlier
        return prefs.getString("custom_emergency", null)?.takeIf { it.isNotBlank() }
    }

    fun setCustomEmergencyNumber(regionCode: String, number: String?) {
        val key = "custom_emergency_${regionCode.uppercase(Locale.US)}"
        val clean = number?.trim()?.takeIf { it.isNotBlank() }
        val standard = EmergencyDirectory.emergencyNumberFor(regionCode)
        val editor = prefs.edit()
        // Clear legacy global key so per-region overrides stay independent
        editor.remove("custom_emergency")
        if (clean == null || clean == standard) {
            editor.remove(key)
        } else {
            editor.putString(key, clean)
        }
        editor.apply()
    }

    fun getAppearance(): AppearanceMode {
        val raw = prefs.getString("appearance", AppearanceMode.LIGHT.name)
        return AppearanceMode.entries.firstOrNull { it.name == raw } ?: AppearanceMode.LIGHT
    }

    fun setAppearance(mode: AppearanceMode) {
        prefs.edit().putString("appearance", mode.name).apply()
    }

    fun getPendingEmail(): String? = prefs.getString("pending_email", null)?.takeIf { it.isNotBlank() }

    fun setPendingEmail(email: String?) {
        val clean = email?.trim()?.takeIf { it.isNotBlank() }
        if (clean == null) {
            prefs.edit().remove("pending_email").apply()
        } else {
            prefs.edit().putString("pending_email", clean).apply()
        }
    }

    fun getLanguage(): AppLanguage {
        val saved = prefs.getString("app_language", null)
        return AppLanguage.fromCode(saved) ?: AppLanguage.fromDeviceLocale()
    }

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString("app_language", language.code).apply()
    }

    fun getDismissedUpdateTag(): String? =
        prefs.getString("dismissed_update_tag", null)?.takeIf { it.isNotBlank() }

    fun setDismissedUpdateTag(tag: String?) {
        val clean = tag?.trim()?.takeIf { it.isNotBlank() }
        if (clean == null) {
            prefs.edit().remove("dismissed_update_tag").apply()
        } else {
            prefs.edit().putString("dismissed_update_tag", clean).apply()
        }
    }

    fun getCustomUpdateRepo(): String? =
        prefs.getString("custom_update_repo", null)?.takeIf { it.isNotBlank() }

    fun setCustomUpdateRepo(repo: String?) {
        val clean = AppUpdateChecker.normalizeRepoSlug(repo)
        if (clean == null) {
            prefs.edit().remove("custom_update_repo").apply()
        } else {
            prefs.edit().putString("custom_update_repo", clean).apply()
        }
    }

    fun hasRequestedNotificationPermission(): Boolean =
        prefs.getBoolean("requested_notification_permission", false)

    fun markNotificationPermissionRequested() {
        prefs.edit().putBoolean("requested_notification_permission", true).apply()
    }
}
