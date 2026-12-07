package com.renoko.app.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.renoko.app.R
import com.renoko.app.data.ScannedMedicine
import com.renoko.app.data.formatTimeLabel
import com.renoko.app.ui.components.RenokoBanner
import com.renoko.app.ui.components.RenokoBannerKind
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoEmergencyPill
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoTextField
import com.renoko.app.ui.theme.LocalRenokoColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

private enum class ScanStep(val stepNumber: Int) {
    TIPS(1),
    CHECK(2),
    READING(3),
    REVIEW(4),
    DONE(5)
}

private data class ScanDraft(
    val key: String = UUID.randomUUID().toString(),
    val name: String = "",
    val strength: String = "",
    val form: String = "tablet",
    val amount: String = "",
    val food: String = "any",
    val times: List<String> = emptyList(),
    val timesSuggested: Boolean = false,
    val durationDays: Int? = null,
    val quantity: Int? = null,
    val asNeeded: Boolean = false,
    val source: List<String> = emptyList(),
    val handwritten: Boolean = false,
    val confidence: String = "high",
    val handwrittenNote: String? = null
)

private data class DraftValidationErrors(
    val name: String? = null,
    val amount: String? = null,
    val times: String? = null
) {
    fun hasAny(): Boolean = name != null || amount != null || times != null
}

private val SCAN_TIPS = listOf(
    "Works with handwritten doctor prescriptions and printed labels",
    "Lay the paper flat in bright, even light",
    "Keep handwriting sharp and right-side up",
    "Avoid glare, shadows, and blurry close-ups"
)

/**
 * Exact 5-step Figma Scan Prescription flow ("meds-scan / tips" 21:154, "review" 21:187, "done" 21:206)
 * matching src/features/scan/scan-flow.tsx. Nothing is saved until the user reviews and confirms every detail.
 */
@Composable
fun ScanPrescriptionScreen(
    emergencyNumber: String,
    onScanBitmap: (Bitmap, (Result<List<ScannedMedicine>>) -> Unit) -> Unit,
    onSaveMedicines: (List<ScannedMedicine>, onSuccess: (Int) -> Unit, onError: (String) -> Unit) -> Unit,
    onClose: () -> Unit,
    onViewMedicines: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    var step by remember { mutableStateOf(ScanStep.TIPS) }
    var capturedFile by remember { mutableStateOf<File?>(null) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cameraPermissionDenied by remember { mutableStateOf(false) }
    var readWarning by remember { mutableStateOf<String?>(null) }
    var readFailedOrEmpty by remember { mutableStateOf(false) }
    var drafts by remember { mutableStateOf<List<ScanDraft>>(emptyList()) }
    var errorsByKey by remember { mutableStateOf<Map<String, DraftValidationErrors>>(emptyMap()) }
    var saving by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    var savedCount by remember { mutableIntStateOf(0) }
    var photoDeleted by remember { mutableStateOf(false) }

    fun cleanupTempPhoto(): Boolean {
        val f = capturedFile
        capturedFile = null
        return if (f != null && f.exists()) f.delete() else false
    }

    fun cleanupLeftoverPhotos() {
        val dir = File(context.cacheDir, "scan_photos")
        if (dir.exists()) {
            dir.listFiles()?.forEach { runCatching { it.delete() } }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { cleanupLeftoverPhotos() }
    }

    DisposableEffect(Unit) {
        onDispose { cleanupTempPhoto() }
    }

    LaunchedEffect(step) {
        scrollState.scrollTo(0)
    }

    val closeFlow = {
        cleanupTempPhoto()
        photoBitmap = null
        onClose()
    }

    BackHandler(onBack = closeFlow)

    // Camera capture via FileProvider into cacheDir/scan_photos/
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val file = pendingCameraFile
        pendingCameraFile = null
        if (success && file != null && file.exists()) {
            cleanupTempPhoto()
            capturedFile = file
            scope.launch {
                val bmp = withContext(Dispatchers.IO) {
                    decodeCameraFileWithOrientation(file.absolutePath)
                }
                if (bmp != null) {
                    photoBitmap = bmp
                    step = ScanStep.CHECK
                } else {
                    readWarning = "Could not load the captured photo. Please try again."
                }
            }
        } else {
            file?.delete()
        }
    }

    fun launchCameraNow() {
        val dir = File(context.cacheDir, "scan_photos").apply { mkdirs() }
        val file = File(dir, "rx_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        pendingCameraFile = file
        takePictureLauncher.launch(uri)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            cameraPermissionDenied = false
            launchCameraNow()
        } else {
            cameraPermissionDenied = true
        }
    }

    fun requestCameraAndCapture() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            cameraPermissionDenied = false
            launchCameraNow()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Zero-permission Android Photo Picker (Google Play compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val bmp = withContext(Dispatchers.IO) { decodeBitmapFromUri(context, uri) }
                if (bmp != null) {
                    cleanupTempPhoto()
                    photoBitmap = bmp
                    cameraPermissionDenied = false
                    step = ScanStep.CHECK
                }
            }
        }
    }

    fun pickPhotoFromLibrary() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun analyzePhoto() {
        val bmp = photoBitmap ?: return
        step = ScanStep.READING
        readWarning = null
        readFailedOrEmpty = false
        onScanBitmap(bmp) { result ->
            result.onSuccess { found ->
                if (found.isEmpty()) {
                    readWarning = "Renoko could not find a medicine in this photo. Try again in brighter light, or type it below."
                    readFailedOrEmpty = true
                    drafts = listOf(ScanDraft())
                } else {
                    readWarning = null
                    readFailedOrEmpty = false
                    drafts = found.map { m ->
                        ScanDraft(
                            name = m.name,
                            strength = m.strength,
                            form = m.form,
                            amount = m.amount,
                            food = m.food,
                            times = m.times,
                            timesSuggested = m.timesSuggested,
                            durationDays = m.durationDays,
                            quantity = m.quantity,
                            asNeeded = m.asNeeded,
                            source = m.source,
                            handwritten = m.handwritten,
                            confidence = m.confidence,
                            handwrittenNote = m.handwrittenNote
                        )
                    }
                }
                errorsByKey = emptyMap()
                step = ScanStep.REVIEW
            }.onFailure { err ->
                readWarning = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Renoko could not read this photo. Try again in brighter light, or type the medicine below."
                readFailedOrEmpty = true
                drafts = listOf(ScanDraft())
                errorsByKey = emptyMap()
                step = ScanStep.REVIEW
            }
        }
    }

    fun validateAndSave() {
        if (saving) return
        val foundErrors = drafts.associate { d ->
            d.key to DraftValidationErrors(
                name = if (d.name.trim().isEmpty()) "Enter the medicine name from your prescription." else null,
                amount = if (d.amount.trim().isEmpty()) "Enter how much to take each time, as your prescription says (for example, 1 tablet)." else null,
                times = if (d.times.isEmpty()) {
                    if (d.asNeeded) "This medicine is taken only when needed. Add a time if you want a reminder, or remove it."
                    else "Add at least one time to take it."
                } else null
            )
        }
        errorsByKey = foundErrors
        if (foundErrors.values.any { it.hasAny() }) return

        saving = true
        saveError = null
        val payload = drafts.map { d ->
            ScannedMedicine(
                name = d.name.trim(),
                strength = d.strength.trim(),
                form = d.form.trim().ifEmpty { "tablet" },
                amount = d.amount.trim(),
                food = d.food,
                times = d.times.sorted(),
                timesSuggested = d.timesSuggested,
                durationDays = d.durationDays,
                quantity = d.quantity,
                asNeeded = d.asNeeded,
                source = d.source,
                handwritten = d.handwritten,
                confidence = d.confidence,
                handwrittenNote = d.handwrittenNote
            )
        }
        onSaveMedicines(
            payload,
            { count ->
                saving = false
                savedCount = count
                photoDeleted = cleanupTempPhoto()
                photoBitmap = null
                step = ScanStep.DONE
            },
            { msg ->
                saving = false
                saveError = msg
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(scrollState)
            .padding(horizontal = 17.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Shared Figma scan header: Close (left) + Emergency pill (right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = closeFlow)
                    .padding(end = 8.dp)
                    .testTag("scan_close_button"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = RenokoIcons.Close,
                    contentDescription = "Close",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "Close",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            RenokoEmergencyPill(emergencyNumber = emergencyNumber)
        }

        Text(
            text = "Step ${step.stepNumber} of 5",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        when (step) {
            ScanStep.TIPS -> {
                Text(
                    text = "Before you scan",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Image(
                    painter = painterResource(R.drawable.mascot_scan_prescription),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 180.dp, height = 189.dp)
                        .align(Alignment.CenterHorizontally)
                )

                RenokoCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SCAN_TIPS.forEach { tip ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = RenokoIcons.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = tip,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                RenokoBanner(
                    text = "Your photo is only used to read medicine details, and Renoko deletes its temporary copy when you finish.",
                    icon = RenokoIcons.Lock
                )

                if (cameraPermissionDenied) {
                    RenokoBanner(
                        text = "Camera access was denied. You can allow it in Android Settings or choose a photo from your library below.",
                        kind = RenokoBannerKind.WARNING
                    )
                }

                RenokoButton(
                    label = "Take a photo",
                    icon = RenokoIcons.Scan,
                    block = true,
                    onClick = { requestCameraAndCapture() },
                    modifier = Modifier.testTag("scan_take_photo_button")
                )

                RenokoButton(
                    label = "Choose a photo instead",
                    variant = RenokoButtonStyle.TEXT,
                    block = true,
                    onClick = { pickPhotoFromLibrary() },
                    modifier = Modifier.testTag("scan_choose_photo_button")
                )

                RenokoButton(
                    label = "Type medicine manually",
                    variant = RenokoButtonStyle.TEXT,
                    block = true,
                    onClick = {
                        readWarning = null
                        readFailedOrEmpty = false
                        drafts = listOf(ScanDraft(times = listOf("08:00")))
                        errorsByKey = emptyMap()
                        step = ScanStep.REVIEW
                    },
                    modifier = Modifier.testTag("scan_manual_entry_button")
                )
            }

            ScanStep.CHECK -> {
                Text(
                    text = "Check the photo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                photoBitmap?.let { bmp ->
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Your prescription photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    )
                }

                Text(
                    text = "Make sure the doctor's handwriting or label is upright and in focus before scanning.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                RenokoButton(
                    label = "Rotate photo 90°",
                    icon = RenokoIcons.Refresh,
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        photoBitmap = photoBitmap?.let { rotateBitmap90(it) }
                    },
                    modifier = Modifier.testTag("scan_rotate_photo_button")
                )

                RenokoButton(
                    label = "Use this photo",
                    block = true,
                    onClick = { analyzePhoto() },
                    modifier = Modifier.testTag("scan_use_photo_button")
                )

                RenokoButton(
                    label = "Retake",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = {
                        cleanupTempPhoto()
                        photoBitmap = null
                        requestCameraAndCapture()
                    },
                    modifier = Modifier.testTag("scan_retake_button")
                )

                RenokoButton(
                    label = "Choose another photo",
                    variant = RenokoButtonStyle.TEXT,
                    block = true,
                    onClick = { pickPhotoFromLibrary() }
                )
            }

            ScanStep.READING -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Image(
                        painter = painterResource(R.drawable.mascot_scan_prescription),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(width = 180.dp, height = 189.dp)
                    )
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Reading your prescription…",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Deciphering printed and handwritten doctor notes. You will review every detail before saving.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            ScanStep.REVIEW -> {
                val hasHandwritten = drafts.any { it.handwritten }
                val hasLowConfidence = drafts.any { it.confidence == "low" }
                var showPhotoPreview by remember { mutableStateOf(false) }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Check the details",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (photoBitmap != null) {
                        RenokoButton(
                            label = if (showPhotoPreview) "Hide photo" else "View photo",
                            variant = RenokoButtonStyle.TEXT,
                            onClick = { showPhotoPreview = !showPhotoPreview },
                            modifier = Modifier.testTag("scan_toggle_photo_preview")
                        )
                    }
                }

                if (showPhotoPreview) {
                    photoBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Your prescription photo for comparison",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                }

                if (readWarning != null) {
                    RenokoBanner(
                        text = readWarning!!,
                        kind = RenokoBannerKind.WARNING
                    )
                } else if (hasHandwritten || hasLowConfidence) {
                    RenokoBanner(
                        text = if (hasLowConfidence) {
                            "Some handwriting was hard to read. Compare closely with your prescription and confirm the medicine name and dose with your pharmacist."
                        } else {
                            "Handwritten prescription detected. Doctor handwriting and shorthand can be misread—please verify every name, strength, and time with your prescription or pharmacist."
                        },
                        kind = RenokoBannerKind.WARNING
                    )
                } else {
                    RenokoBanner(
                        text = "Renoko read these from your photo and may have made mistakes. Compare each detail with your prescription and fix anything that is wrong."
                    )
                }

                if (readFailedOrEmpty) {
                    RenokoButton(
                        label = "Take the photo again",
                        variant = RenokoButtonStyle.OUTLINED,
                        block = true,
                        onClick = { requestCameraAndCapture() }
                    )
                }

                drafts.forEachIndexed { index, draft ->
                    ScanDraftCard(
                        draft = draft,
                        index = index,
                        total = drafts.size,
                        errors = errorsByKey[draft.key] ?: DraftValidationErrors(),
                        onUpdate = { updated ->
                            drafts = drafts.map { if (it.key == draft.key) updated else it }
                            errorsByKey = errorsByKey.toMutableMap().apply { remove(draft.key) }
                        },
                        onRemove = if (drafts.size > 1) {
                            { drafts = drafts.filterNot { it.key == draft.key } }
                        } else null
                    )
                }

                if (drafts.size < 8) {
                    RenokoButton(
                        label = "Add a medicine Renoko missed",
                        icon = RenokoIcons.Plus,
                        variant = RenokoButtonStyle.OUTLINED,
                        block = true,
                        onClick = { drafts = drafts + ScanDraft() },
                        modifier = Modifier.testTag("scan_add_missed_button")
                    )
                }

                if (saveError != null) {
                    RenokoBanner(text = saveError!!, kind = RenokoBannerKind.WARNING)
                }

                Text(
                    text = "Renoko only repeats what your prescription says. It does not suggest or change doses. If something is unclear, ask your pharmacist or doctor.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                RenokoButton(
                    label = if (drafts.size == 1) "Save this medicine" else "Save ${drafts.size} medicines",
                    block = true,
                    busy = saving,
                    onClick = { validateAndSave() },
                    modifier = Modifier.testTag("scan_save_medicines_button")
                )
            }

            ScanStep.DONE -> {
                Text(
                    text = "All set",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Image(
                    painter = painterResource(R.drawable.mascot_scan_prescription),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .size(width = 180.dp, height = 189.dp)
                        .align(Alignment.CenterHorizontally)
                )

                Text(
                    text = if (savedCount == 1) "1 medicine added" else "$savedCount medicines added",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "They are on your Today list. You can change them any time in Meds.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                if (photoDeleted) {
                    RenokoBanner(
                        text = "Renoko deleted its temporary copy of your photo.",
                        icon = RenokoIcons.Lock
                    )
                }

                RenokoButton(
                    label = "View my medicines",
                    block = true,
                    onClick = onViewMedicines,
                    modifier = Modifier.testTag("scan_view_medicines_button")
                )
            }
        }

        Spacer(Modifier.height(24.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScanDraftCard(
    draft: ScanDraft,
    index: Int,
    total: Int,
    errors: DraftValidationErrors,
    onUpdate: (ScanDraft) -> Unit,
    onRemove: (() -> Unit)?
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val heading = if (total > 1) "Medicine ${index + 1} of $total" else "Medicine"

    val endDayLabel = draft.durationDays?.let { days ->
        val end = LocalDate.now().plusDays((days - 1).coerceAtLeast(0).toLong())
        end.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
    }

    fun openTimePicker(existingIndex: Int?) {
        val current = existingIndex?.let { draft.times.getOrNull(it) } ?: "09:00"
        val parts = current.split(":")
        val initHour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val initMin = parts.getOrNull(1)?.toIntOrNull() ?: 0
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                val hhmm = String.format(Locale.US, "%02d:%02d", hourOfDay, minute)
                val others = if (existingIndex != null) {
                    draft.times.filterIndexed { i, _ -> i != existingIndex }
                } else {
                    draft.times
                }
                val merged = (others + hhmm).distinct().sorted().take(8)
                onUpdate(draft.copy(times = merged, timesSuggested = false))
            },
            initHour,
            initMin,
            false
        ).show()
    }

    RenokoCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleLarge,
                    color = cs.onSurface
                )
                if (onRemove != null) {
                    RenokoButton(
                        label = "Remove",
                        variant = RenokoButtonStyle.TEXT,
                        tone = cs.error,
                        onClick = onRemove
                    )
                }
            }

            if (draft.handwritten || draft.confidence != "high") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (draft.handwritten) {
                        Surface(
                            shape = CircleShape,
                            color = cs.primaryContainer
                        ) {
                            Text(
                                text = "Handwritten Rx",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (draft.confidence == "low") {
                        Surface(
                            shape = CircleShape,
                            color = cs.errorContainer
                        ) {
                            Text(
                                text = "Hard to read · Verify with pharmacist",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onErrorContainer,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    } else if (draft.confidence == "medium") {
                        Surface(
                            shape = CircleShape,
                            color = ext.warningContainer
                        ) {
                            Text(
                                text = "Double-check spelling & dose",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ext.warning,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            if (!draft.handwrittenNote.isNullOrBlank()) {
                RenokoBanner(
                    text = draft.handwrittenNote,
                    kind = if (draft.confidence == "low") RenokoBannerKind.WARNING else RenokoBannerKind.INFO
                )
            }

            if (draft.source.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height((draft.source.size * 22 + 22).dp)
                            .background(cs.outline, RoundedCornerShape(2.dp))
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (draft.handwritten) "Read from handwriting" else "From your photo",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                        draft.source.forEach { line ->
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurface
                            )
                        }
                    }
                }
            }

            RenokoTextField(
                label = "Medicine name",
                value = draft.name,
                onValueChange = { onUpdate(draft.copy(name = it)) },
                placeholder = "For example, Amlodipine",
                error = errors.name
            )

            RenokoTextField(
                label = "Strength (optional)",
                value = draft.strength,
                onValueChange = { onUpdate(draft.copy(strength = it)) },
                placeholder = "For example, 5 mg"
            )

            RenokoTextField(
                label = "How much each time",
                value = draft.amount,
                onValueChange = { onUpdate(draft.copy(amount = it)) },
                placeholder = "As written, for example 1 tablet",
                error = errors.amount
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Times to take it",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )

                if (draft.timesSuggested && draft.times.isNotEmpty()) {
                    RenokoBanner(
                        text = "Renoko set these times from how often your prescription says. Change them to when you take it."
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    draft.times.forEachIndexed { idx, time ->
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = cs.surface,
                            border = BorderStroke(1.dp, cs.outline)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .clickable { openTimePicker(idx) }
                                        .padding(start = 12.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = RenokoIcons.Clock,
                                        contentDescription = null,
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = formatTimeLabel(time),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = cs.onSurface
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clickable {
                                            onUpdate(draft.copy(times = draft.times.filterIndexed { j, _ -> j != idx }))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = RenokoIcons.Close,
                                        contentDescription = "Remove ${formatTimeLabel(time)}",
                                        tint = cs.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (draft.times.size < 8) {
                    RenokoButton(
                        label = "Add a time",
                        icon = RenokoIcons.Plus,
                        variant = RenokoButtonStyle.TEXT,
                        onClick = { openTimePicker(null) }
                    )
                }

                if (errors.times != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Alert,
                            contentDescription = null,
                            tint = cs.error,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = errors.times,
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.error
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Food",
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurface
                )
                listOf(
                    "any" to "Any time",
                    "with" to "With food",
                    "without" to "Without food"
                ).forEach { (code, label) ->
                    val selected = draft.food == code
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onUpdate(draft.copy(food = code)) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .border(
                                    width = 2.dp,
                                    color = if (selected) cs.primary else cs.outline,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary)
                                )
                            }
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = cs.onSurface
                        )
                    }
                }
            }

            if (endDayLabel != null) {
                val days = draft.durationDays ?: 0
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "For $days days, until $endDayLabel",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    RenokoButton(
                        label = "No end date",
                        variant = RenokoButtonStyle.TEXT,
                        onClick = { onUpdate(draft.copy(durationDays = null)) }
                    )
                }
            }
        }
    }
}

private fun decodeCameraFileWithOrientation(path: String): Bitmap? {
    return runCatching {
        val raw = BitmapFactory.decodeFile(path) ?: return null
        val exif = ExifInterface(path)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) raw else rotateBitmap(raw, degrees)
    }.getOrNull()
}

private fun rotateBitmap90(src: Bitmap): Bitmap = rotateBitmap(src, 90f)

private fun rotateBitmap(src: Bitmap, degrees: Float): Bitmap {
    val matrix = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
}

private fun decodeBitmapFromUri(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                decoder.isMutableRequired = false
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }
    }.getOrNull()
}
