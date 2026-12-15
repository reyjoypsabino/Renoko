package com.renoko.app.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.renoko.app.data.AppearanceMode
import com.renoko.app.data.DoseStatus
import com.renoko.app.data.EmergencyDirectory
import com.renoko.app.data.ProfileDetailsHelper
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.RenokoUiState
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.time.LocalDate
import android.provider.Settings
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume

fun openEmergencyDialer(context: Context, phoneNumber: String) {
    val clean = phoneNumber.replace(Regex("[^\\d+]"), "")
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean"))
    runCatching { context.startActivity(intent) }
}

fun hasFineLocationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

fun hasClinicLocationPermission(context: Context): Boolean {
    val coarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    return coarse || hasFineLocationPermission(context)
}

fun isDeviceLocationEnabled(context: Context): Boolean {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return false
    return runCatching { LocationManagerCompat.isLocationEnabled(locationManager) }.getOrDefault(false)
}

fun openLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

fun openAppLocationSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun isValidCoordinates(location: Location): Boolean =
    location.latitude.isFinite() && location.longitude.isFinite() &&
        location.latitude in -90.0..90.0 && location.longitude in -180.0..180.0 &&
        (location.latitude != 0.0 || location.longitude != 0.0)

private fun locationAccuracyMeters(location: Location): Float =
    if (location.hasAccuracy() && location.accuracy > 0f) location.accuracy else Float.MAX_VALUE

private fun isBetterLocation(candidate: Location, currentBest: Location?): Boolean {
    if (currentBest == null) return true
    val candAcc = locationAccuracyMeters(candidate)
    val bestAcc = locationAccuracyMeters(currentBest)
    val timeDelta = candidate.time - currentBest.time
    // Strongly prefer significantly newer fixes (> 2 min newer)
    if (timeDelta > 120_000L) return true
    if (timeDelta < -120_000L) return false
    // Otherwise prefer higher precision (smaller accuracy radius)
    return candAcc < bestAcc
}

@SuppressLint("MissingPermission")
suspend fun resolveCurrentDeviceLocation(context: Context): Location? {
    if (!hasClinicLocationPermission(context)) return null
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
        ?: return null
    if (!isDeviceLocationEnabled(context)) return null

    val hasFine = hasFineLocationPermission(context)
    val activeProviders = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(LocationManager.FUSED_PROVIDER)
        }
        if (hasFine) {
            add(LocationManager.GPS_PROVIDER)
        }
        add(LocationManager.NETWORK_PROVIDER)
    }.distinct().filter { provider ->
        runCatching { locationManager.isProviderEnabled(provider) }.getOrDefault(false)
    }

    val cacheProviders = (activeProviders + LocationManager.PASSIVE_PROVIDER).distinct()
    val now = System.currentTimeMillis()
    val validCached = cacheProviders
        .mapNotNull { provider ->
            runCatching { locationManager.getLastKnownLocation(provider) }.getOrNull()
        }
        .filter { isValidCoordinates(it) }

    // Return immediately only if we already have a very fresh (< 60s) and accurate (<= 150m) fix.
    val immediateFreshCached = validCached
        .filter { (now - it.time) in 0L..60_000L && locationAccuracyMeters(it) <= 150f }
        .minByOrNull { locationAccuracyMeters(it) }
    if (immediateFreshCached != null) {
        return immediateFreshCached
    }

    // Race all enabled providers (FUSED, GPS, NETWORK) simultaneously so a stuck/coarse provider
    // never prevents a precise live fix from arriving.
    var freshBest: Location? = null
    if (activeProviders.isNotEmpty()) {
        withTimeoutOrNull(7_000L) {
            coroutineScope {
                val results = Channel<Location?>(capacity = activeProviders.size)
                val jobs = activeProviders.map { provider ->
                    launch {
                        val loc = suspendCancellableCoroutine<Location?> { cont ->
                            val signal = CancellationSignal()
                            cont.invokeOnCancellation { signal.cancel() }
                            runCatching {
                                LocationManagerCompat.getCurrentLocation(
                                    locationManager,
                                    provider,
                                    signal,
                                    ContextCompat.getMainExecutor(context)
                                ) { received ->
                                    if (cont.isActive) cont.resume(received)
                                }
                            }.onFailure {
                                if (cont.isActive) cont.resume(null)
                            }
                        }
                        results.trySend(loc)
                    }
                }

                var receivedCount = 0
                try {
                    while (receivedCount < activeProviders.size) {
                        val waitMs = if (freshBest != null) 2_500L else 6_500L
                        val next = withTimeoutOrNull(waitMs) { results.receive() } ?: break
                        receivedCount++
                        if (next != null && isValidCoordinates(next) && isBetterLocation(next, freshBest)) {
                            freshBest = next
                            // High-precision fix achieved — no need to keep waiting.
                            if (locationAccuracyMeters(next) <= 100f) {
                                break
                            }
                        }
                    }
                } finally {
                    jobs.forEach { it.cancel() }
                    results.close()
                }
            }
        }
    }

    if (freshBest != null) {
        return freshBest
    }

    // Fallback to cached location ONLY if reasonably recent (<= 30 min) and accurate (<= 2 km),
    // so we never open Maps in a different city from an old cached fix.
    val thirtyMinutesMs = 30L * 60L * 1000L
    return validCached
        .filter { (System.currentTimeMillis() - it.time) in 0L..thirtyMinutesMs && locationAccuracyMeters(it) <= 2_000f }
        .minByOrNull { locationAccuracyMeters(it) }
}

fun buildClinicsMapsIntents(
    latitude: Double? = null,
    longitude: Double? = null,
    regionName: String? = null
): List<Intent> {
    val hasValidCoords = latitude != null && longitude != null &&
        latitude.isFinite() && longitude.isFinite() &&
        latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
        (latitude != 0.0 || longitude != 0.0)

    if (hasValidCoords) {
        val latStr = String.format(Locale.US, "%.5f", latitude)
        val lngStr = String.format(Locale.US, "%.5f", longitude)
        val geoUri = Uri.parse("geo:$latStr,$lngStr?z=15&q=${Uri.encode("clinics")}")
        val webUri = Uri.parse("https://www.google.com/maps/search/clinics/@$latStr,$lngStr,15z")
        return listOf(
            Intent(Intent.ACTION_VIEW, geoUri).setPackage("com.google.android.apps.maps"),
            Intent(Intent.ACTION_VIEW, geoUri),
            Intent(Intent.ACTION_VIEW, webUri)
        )
    }

    val geoFallbackUri = Uri.parse("geo:0,0?q=${Uri.encode("clinics near me")}")
    val webQuery = if (!regionName.isNullOrBlank()) {
        "clinics near me $regionName"
    } else {
        "clinics near me"
    }
    val webFallbackUri = Uri.parse(
        "https://www.google.com/maps/search/?api=1&query=${Uri.encode(webQuery)}"
    )
    return listOf(
        Intent(Intent.ACTION_VIEW, geoFallbackUri).setPackage("com.google.android.apps.maps"),
        Intent(Intent.ACTION_VIEW, geoFallbackUri),
        Intent(Intent.ACTION_VIEW, webFallbackUri)
    )
}

fun openClinicsInMaps(
    context: Context,
    latitude: Double? = null,
    longitude: Double? = null,
    regionName: String? = null
) {
    val intents = buildClinicsMapsIntents(
        latitude = latitude,
        longitude = longitude,
        regionName = regionName
    )
    for (intent in intents) {
        val launched = runCatching {
            if (intent.resolveActivity(context.packageManager) != null) {
                context.startActivity(intent)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        if (launched) return
    }
    // Last-resort direct start on the web URL if resolveActivity was filtered.
    runCatching { context.startActivity(intents.last()) }
}

fun shareDoctorSummary(context: Context, uiState: RenokoUiState) {
    val dateFmt = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
    val sb = StringBuilder()
    sb.appendLine("Renoko Health Summary (${dateFmt.format(Date())})")
    sb.appendLine("Note: Self-logged summary for your clinician. Renoko does not diagnose.")
    val age = ProfileDetailsHelper.calculateAge(uiState.profile?.birthDate)
    val sex = ProfileDetailsHelper.sexLabel(uiState.profile?.sex)
    val patientBits = listOfNotNull(
        uiState.profile?.firstName?.takeIf { it.isNotBlank() },
        age?.let { "$it years old" },
        sex
    )
    if (patientBits.isNotEmpty()) {
        sb.appendLine("Patient: ${patientBits.joinToString(" · ")}")
    }
    sb.appendLine()
    sb.appendLine("Medicines (${uiState.medicines.size}):")
    if (uiState.medicines.isEmpty()) {
        sb.appendLine("- None recorded")
    } else {
        uiState.medicines.forEach { med ->
            sb.appendLine("- ${med.name} ${med.strength} (${med.scheduleSummary()})".trim())
        }
    }
    sb.appendLine()
    sb.appendLine("Recent Vitals (last 30 days):")
    val cutoff = System.currentTimeMillis() - 30L * 24L * 3600L * 1000L
    val recentVitals = uiState.vitals.filter { (it.measuredAt?.toDate()?.time ?: System.currentTimeMillis()) >= cutoff }
    if (recentVitals.isEmpty()) {
        sb.appendLine("- No readings recorded")
    } else {
        recentVitals.take(25).forEach { v ->
            val whenStr = v.measuredAt?.toDate()?.let { dateFmt.format(it) } ?: "Recent"
            sb.appendLine("- $whenStr: ${v.type.replace('-', ' ')} ${v.displayValue()}")
        }
    }

    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "Renoko Health Summary")
        putExtra(Intent.EXTRA_TEXT, sb.toString())
    }
    runCatching { context.startActivity(Intent.createChooser(sendIntent, "Share health summary")) }
}

/** Figma "brand / heart": the Renoko heart with a pulse line drawn in theme colors. */
@Composable
fun BrandHeart(size: Dp = 30.dp, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val height = size * (39.875f / 44f)

    Canvas(modifier = modifier.size(width = size, height = height)) {
        val sx = this.size.width / 44f
        val sy = this.size.height / 39.875f

        val heart = Path().apply {
            moveTo(22f * sx, 37.8125f * sy)
            cubicTo(
                20.625f * sx, 36.7812f * sy,
                4.125f * sx, 26.125f * sy,
                4.125f * sx, 14.0938f * sy
            )
            cubicTo(
                4.125f * sx, 7.975f * sy,
                8.8f * sx, 3.4375f * sy,
                14.4375f * sx, 3.4375f * sy
            )
            cubicTo(
                17.7375f * sx, 3.4375f * sy,
                20.35f * sx, 5.01875f * sy,
                22f * sx, 7.5625f * sy
            )
            cubicTo(
                23.65f * sx, 5.01875f * sy,
                26.2625f * sx, 3.4375f * sy,
                29.5625f * sx, 3.4375f * sy
            )
            cubicTo(
                35.2f * sx, 3.4375f * sy,
                39.875f * sx, 7.975f * sy,
                39.875f * sx, 14.0938f * sy
            )
            cubicTo(
                39.875f * sx, 26.125f * sy,
                23.375f * sx, 36.7812f * sy,
                22f * sx, 37.8125f * sy
            )
            close()
        }
        drawPath(heart, color = primary)

        val pulse = Path().apply {
            moveTo(8.25f * sx, 20.625f * sy)
            lineTo(15.8125f * sx, 20.625f * sy)
            lineTo(19.25f * sx, 13.0625f * sy)
            lineTo(24.75f * sx, 28.1875f * sy)
            lineTo(28.1875f * sx, 20.625f * sy)
            lineTo(35.75f * sx, 20.625f * sy)
        }
        drawPath(
            path = pulse,
            color = onPrimary,
            style = Stroke(
                width = 2.75f * sx,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

enum class RenokoButtonStyle {
    PRIMARY,
    OUTLINED,
    EMERGENCY,
    DANGER,
    TEXT
}

/** Figma component "Button": full pill radius, 48dp min height, 5 styles. */
@Composable
fun RenokoButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: RenokoButtonStyle = RenokoButtonStyle.PRIMARY,
    icon: ImageVector? = null,
    leadingContent: (@Composable () -> Unit)? = null,
    block: Boolean = false,
    busy: Boolean = false,
    enabled: Boolean = true,
    tone: Color? = null
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme

    val bgColor = when (variant) {
        RenokoButtonStyle.PRIMARY -> cs.primary
        RenokoButtonStyle.EMERGENCY -> ext.critical
        RenokoButtonStyle.DANGER -> cs.error
        RenokoButtonStyle.OUTLINED, RenokoButtonStyle.TEXT -> Color.Transparent
    }
    val fgColor = when (variant) {
        RenokoButtonStyle.PRIMARY -> cs.onPrimary
        RenokoButtonStyle.EMERGENCY -> ext.onCritical
        RenokoButtonStyle.DANGER -> ext.onCritical
        RenokoButtonStyle.OUTLINED -> tone ?: cs.onSurface
        RenokoButtonStyle.TEXT -> tone ?: cs.primary
    }
    val border = if (variant == RenokoButtonStyle.OUTLINED) {
        BorderStroke(1.dp, cs.outline)
    } else null

    val horizontalPadding = if (variant == RenokoButtonStyle.TEXT) 8.dp else 16.dp
    val clickableEnabled = enabled && !busy

    Surface(
        onClick = onClick,
        enabled = clickableEnabled,
        shape = CircleShape,
        color = bgColor,
        border = border,
        modifier = modifier
            .then(if (block) Modifier.fillMaxWidth() else Modifier)
            .defaultMinSize(minHeight = 48.dp)
            .alpha(if (enabled) 1f else 0.5f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = fgColor,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
            } else if (leadingContent != null) {
                leadingContent()
                Spacer(Modifier.width(10.dp))
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fgColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = fgColor,
                textDecoration = if (variant == RenokoButtonStyle.TEXT) TextDecoration.Underline else TextDecoration.None,
                textAlign = TextAlign.Center
            )
        }
    }
}

/** Figma "Feedback/Plus badge": secondaryContainer coral pill with onSecondaryContainer semibold label. */
@Composable
fun RenokoPlusBadge(
    label: String = "Renoko Plus",
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
        )
    }
}

/** Figma "Inputs and controls/Progress bar": 8dp height, 4dp radius, divider track, primary fill. */
@Composable
fun RenokoProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val ext = LocalRenokoColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(ext.divider)
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped)
                .background(MaterialTheme.colorScheme.primary)
        )
    }
}

/** Figma "Inputs and controls/Text field": visible 15sp label above 48dp white 12dp-rounded field. */
@Composable
fun RenokoTextField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String = "",
    error: String? = null,
    singleLine: Boolean = true,
    maxLines: Int = if (singleLine) 1 else 3,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    modifier: Modifier = Modifier,
    inputTestTag: String? = null
) {
    val cs = MaterialTheme.colorScheme
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurface
        )
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = if (placeholder.isNotEmpty()) {
                { Text(placeholder, color = cs.onSurfaceVariant) }
            } else null,
            singleLine = singleLine,
            maxLines = maxLines,
            isError = error != null,
            keyboardOptions = keyboardOptions,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.surface,
                unfocusedContainerColor = cs.surface,
                errorContainerColor = cs.surface,
                unfocusedBorderColor = cs.outline,
                focusedBorderColor = cs.primary,
                errorBorderColor = cs.error
            ),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (inputTestTag != null) Modifier.testTag(inputTestTag) else Modifier)
        )
        if (!error.isNullOrBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = RenokoIcons.Alert,
                    contentDescription = null,
                    tint = cs.error,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.error
                )
            }
        }
    }
}

/** Figma "Sheets/Bottom sheet": 28dp top corners, 36x4dp outline grabber, 26sp title, white surface. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenokoBottomSheet(
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.statusBarsPadding(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            content()
        }
    }
}

/** Figma "Cards and banners/Card": pure surface, 1dp divider border, 12dp radius. */
@Composable
fun RenokoCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalRenokoColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.divider)
    ) {
        Column(content = content)
    }
}

/** Figma "Emergency" pill shown top-right on onboarding and chat header. */
@Composable
fun RenokoEmergencyPill(
    emergencyNumber: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    Surface(
        onClick = { onClick?.invoke() ?: openEmergencyDialer(context, emergencyNumber) },
        shape = CircleShape,
        color = ext.critical,
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .testTag("emergency_pill_button")
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = RenokoIcons.Phone,
                contentDescription = null,
                tint = ext.onCritical,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Emergency",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = ext.onCritical,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/** Figma "Emergency/Call 911 button": 64dp tall pill, largest touch target in the app. */
@Composable
fun CallEmergencyButton(
    number: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    Surface(
        onClick = { openEmergencyDialer(context, number) },
        shape = CircleShape,
        color = ext.critical,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .testTag("call_emergency_button")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = RenokoIcons.Phone,
                contentDescription = null,
                tint = ext.onCritical,
                modifier = Modifier.size(26.dp)
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "Call $number",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = ext.onCritical
            )
        }
    }
}

/** Figma "Emergency/Emergency card": white surface, 2dp critical border, 16dp radius, 64dp call pill. */
@Composable
fun EmergencyCard(
    emergencyNumber: String,
    regionName: String,
    title: String = "Need help now?",
    crisis: Boolean = false,
    regionCode: String? = null,
    customNumberActive: Boolean = false,
    onRegionChanged: ((String) -> Unit)? = null,
    onCustomNumberChanged: ((String?) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val ext = LocalRenokoColors.current
    val crisisLine = if (crisis) EmergencyDirectory.crisisLineFor(regionCode) else null
    var pickingRegion by remember { mutableStateOf(false) }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, ext.critical)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            CallEmergencyButton(number = emergencyNumber)

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = if (customNumberActive) {
                        "Your own emergency number. Standard for $regionName: ${EmergencyDirectory.emergencyNumberFor(regionCode)}."
                    } else {
                        "Emergency number for $regionName."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (onRegionChanged != null) {
                    Text(
                        text = "Change region or number",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        textDecoration = TextDecoration.Underline,
                        modifier = Modifier
                            .clickable { pickingRegion = true }
                            .padding(vertical = 4.dp)
                            .testTag("change_emergency_region_button")
                    )
                }
            }

            if (crisis) {
                HorizontalDivider(color = ext.divider)
                Text(
                    text = if (crisisLine != null) {
                        "You can talk to someone now. ${crisisLine.name} is free and listens without judging. If you can, stay with someone you trust."
                    } else {
                        "Please call emergency services now. If you can, stay with someone you trust."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (crisisLine != null) {
                    RenokoButton(
                        label = "Call ${crisisLine.number}",
                        variant = RenokoButtonStyle.OUTLINED,
                        icon = RenokoIcons.Phone,
                        block = true,
                        onClick = { openEmergencyDialer(context, crisisLine.number) },
                        modifier = Modifier.testTag("call_crisis_button")
                    )
                }
            }
        }
    }

    if (pickingRegion && onRegionChanged != null) {
        RegionPickerDialog(
            selectedCode = regionCode ?: "US",
            customEmergencyNumber = if (customNumberActive) emergencyNumber else null,
            onPick = { code ->
                onRegionChanged(code)
                pickingRegion = false
            },
            onSaveCustomNumber = onCustomNumberChanged?.let { cb ->
                { custom ->
                    cb(custom)
                    pickingRegion = false
                }
            },
            onDismiss = { pickingRegion = false }
        )
    }
}

/** Figma "MascotBanner": primaryContainer, 16dp radius, 96dp mascot on left. */
@Composable
fun MascotBannerCard(
    @DrawableRes mascotRes: Int,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(mascotRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(96.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }
    }
}

/** Figma "Navigation/Profile chip": white pill, 1dp divider border, 32dp primaryContainer initial + chevron-down. */
@Composable
fun ProfileChip(
    name: String,
    initial: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalRenokoColors.current
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.divider),
        modifier = modifier
            .height(44.dp)
            .testTag("profile_chip")
    ) {
        Row(
            modifier = Modifier.padding(start = 6.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = RenokoIcons.ChevronDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/** Figma "List row": 40dp circular primaryContainer avatar, body title, secondary line, chevron, bottom divider. */
@Composable
fun RenokoListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    initial: String? = null,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = true,
    showDivider: Boolean = true,
    modifier: Modifier = Modifier
) {
    val ext = LocalRenokoColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 72.dp)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (icon != null || initial != null) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    if (icon != null) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    } else if (initial != null) {
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (onClick != null && showChevron) {
                Icon(
                    imageVector = RenokoIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showDivider) {
            HorizontalDivider(color = ext.divider)
        }
    }
}

/** Adaptive segmented control: rounded track with inset active pill, centered wrapped labels, and equal heights. */
@Composable
fun RenokoSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val compactLabels = options.size >= 3
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = cs.surface,
        border = BorderStroke(1.dp, cs.outline)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .defaultMinSize(minHeight = 44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) cs.primary else Color.Transparent)
                        .clickable { onSelect(index) }
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                        .testTag("${testTagPrefix}_$index"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = if (compactLabels) {
                            MaterialTheme.typography.labelMedium.copy(
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else {
                            MaterialTheme.typography.labelLarge
                        },
                        color = if (selected) cs.onPrimary else cs.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        softWrap = true,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

enum class RenokoBannerKind {
    INFO,
    WARNING,
    CRITICAL
}

/** Figma "Banner": 12dp radius, icon + secondary text. */
@Composable
fun RenokoBanner(
    text: String,
    kind: RenokoBannerKind = RenokoBannerKind.INFO,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme
    val (bg, fg, defaultIcon) = when (kind) {
        RenokoBannerKind.INFO -> Triple(ext.infoContainer, ext.onInfoContainer, RenokoIcons.Info)
        RenokoBannerKind.WARNING -> Triple(cs.secondaryContainer, cs.onSecondaryContainer, RenokoIcons.Alert)
        RenokoBannerKind.CRITICAL -> Triple(ext.critical, ext.onCritical, RenokoIcons.Alert)
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = icon ?: defaultIcon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(20.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = fg,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** Figma "Checkbox" (24dp) with full-row touch target. */
@Composable
fun RenokoCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .padding(top = 2.dp)
                .size(24.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (checked) cs.primary else cs.surface)
                .border(2.dp, if (checked) cs.primary else cs.outline, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = RenokoIcons.Check,
                    contentDescription = null,
                    tint = cs.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

/** Figma "Cards and banners/Tag" (e.g. "Works offline"). */
@Composable
fun RenokoTag(
    label: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalRenokoColors.current
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = ext.infoContainer
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = ext.onInfoContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/** Inline trend sparkline used on VitalCard when 2+ readings exist. */
@Composable
fun RenokoSparkline(
    values: List<Double>,
    modifier: Modifier = Modifier
) {
    val strokeColor = MaterialTheme.colorScheme.primary
    if (values.size < 2) return

    Canvas(modifier = modifier.size(width = 64.dp, height = 32.dp)) {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 1.0
        val span = (max - min).takeIf { it > 0.0 } ?: 1.0
        val pad = 4.dp.toPx()
        val w = size.width - pad * 2
        val h = size.height - pad * 2
        val step = w / (values.size - 1).coerceAtLeast(1)

        val path = Path()
        values.forEachIndexed { idx, v ->
            val x = pad + idx * step
            val norm = ((v - min) / span).toFloat()
            val y = pad + h * (1f - norm)
            if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
            path = path,
            color = strokeColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        val lastNorm = ((values.last() - min) / span).toFloat()
        drawCircle(
            color = strokeColor,
            radius = 3.dp.toPx(),
            center = Offset(pad + (values.size - 1) * step, pad + h * (1f - lastNorm))
        )
    }
}

/** Figma "SectionTitle": 21sp SemiBold, generous vertical breathing room (24dp top, 12dp bottom). */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.padding(top = 12.dp, bottom = 0.dp)
    )
}

/** Figma "EmptyState": RenokoCard, 136x160dp centered mascot, centered section title & body. */
@Composable
fun EmptyStateCard(
    @DrawableRes mascotRes: Int?,
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    action: (@Composable ColumnScope.() -> Unit)? = null
) {
    RenokoCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (mascotRes != null) {
                Image(
                    painter = painterResource(mascotRes),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(width = 136.dp, height = 160.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (action != null) {
                Spacer(Modifier.height(4.dp))
                action()
            }
        }
    }
}

/** Figma BottomSheet for choosing region AND optionally customizing the local emergency number. */
@Composable
fun RegionPickerDialog(
    selectedCode: String,
    customEmergencyNumber: String? = null,
    onPick: (String) -> Unit,
    onSaveCustomNumber: ((String?) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val ext = LocalRenokoColors.current
    val cs = MaterialTheme.colorScheme
    val regionName = EmergencyDirectory.regionNameFor(selectedCode)
    val standardNumber = EmergencyDirectory.emergencyNumberFor(selectedCode)
    var customInput by remember(selectedCode, customEmergencyNumber) {
        mutableStateOf(customEmergencyNumber.orEmpty())
    }
    var customError by remember { mutableStateOf<String?>(null) }

    RenokoBottomSheet(title = "Region and emergency number", onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RenokoCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    EmergencyDirectory.regions.forEachIndexed { idx, region ->
                        val selected = region.code.equals(selectedCode, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 56.dp)
                                .clickable { onPick(region.code) }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = region.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "Emergency number ${region.number}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = RenokoIcons.Check,
                                    contentDescription = "Selected",
                                    tint = cs.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        if (idx < EmergencyDirectory.regions.lastIndex) {
                            HorizontalDivider(color = ext.divider)
                        }
                    }
                }
            }

            Text(
                text = "Not listed? Renoko uses 112 by default, or enter your own local emergency number below.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )

            if (onSaveCustomNumber != null) {
                RenokoCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        RenokoTextField(
                            label = "Custom emergency number for $regionName (optional)",
                            value = customInput,
                            onValueChange = {
                                customInput = it
                                customError = null
                            },
                            placeholder = "Standard: $standardNumber (e.g. 117 or local hotline)",
                            error = customError,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            inputTestTag = "region_custom_emergency_input"
                        )
                        RenokoButton(
                            label = "Save custom number",
                            block = true,
                            onClick = {
                                if (customInput.trim().isEmpty()) {
                                    onSaveCustomNumber(null)
                                } else {
                                    val err = EmergencyDirectory.emergencyNumberError(customInput)
                                    if (err != null) {
                                        customError = err
                                    } else {
                                        val cleaned = EmergencyDirectory.cleanEmergencyNumber(customInput)
                                        onSaveCustomNumber(if (cleaned == standardNumber) null else cleaned)
                                    }
                                }
                            },
                            modifier = Modifier.testTag("region_save_custom_number_button")
                        )
                        if (!customEmergencyNumber.isNullOrBlank()) {
                            RenokoButton(
                                label = "Use the standard number ($standardNumber)",
                                variant = RenokoButtonStyle.OUTLINED,
                                block = true,
                                onClick = { onSaveCustomNumber(null) },
                                modifier = Modifier.testTag("region_reset_standard_number_button")
                            )
                        }
                    }
                }
            }

            RenokoButton(
                label = "Close",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = onDismiss
            )
        }
    }
}

/** Shared Birthday (DatePickerDialog) + Age (years) + Sex (Female/Male/Other/Skip) fields matching Figma edit-profile-screen.tsx. */
@Composable
fun BirthdayAgeAndSexFields(
    birthDateIso: String?,
    onBirthDateChange: (String?) -> Unit,
    sex: String?,
    onSexChange: (String?) -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val today = remember { LocalDate.now() }
    val calculatedAge = ProfileDetailsHelper.calculateAge(birthDateIso, today)
    val formattedDob = ProfileDetailsHelper.formatBirthDate(birthDateIso)

    var ageInput by remember(birthDateIso) {
        mutableStateOf(calculatedAge?.toString().orEmpty())
    }

    fun openBirthdayPicker() {
        val current = ProfileDetailsHelper.parseBirthDate(birthDateIso)
            ?: today.minusYears(40)
        val dialog = DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = LocalDate.of(year, month + 1, dayOfMonth)
                if (!picked.isAfter(today)) {
                    onBirthDateChange(picked.toString())
                }
            },
            current.year,
            current.monthValue - 1,
            current.dayOfMonth
        )
        val maxMillis = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val minMillis = today.minusYears(120).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        dialog.datePicker.maxDate = maxMillis
        dialog.datePicker.minDate = minMillis
        dialog.show()
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Birthday (optional)",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface
            )
            Surface(
                onClick = { openBirthdayPicker() },
                shape = RoundedCornerShape(12.dp),
                color = cs.surface,
                border = BorderStroke(1.dp, cs.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .testTag("profile_birthday_picker_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = RenokoIcons.Calendar,
                        contentDescription = null,
                        tint = cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = formattedDob ?: "Choose a date",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (formattedDob != null) cs.onSurface else cs.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    if (calculatedAge != null) {
                        Text(
                            text = "$calculatedAge years old",
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
            if (birthDateIso != null) {
                RenokoButton(
                    label = "Remove birthday",
                    variant = RenokoButtonStyle.TEXT,
                    onClick = {
                        ageInput = ""
                        onBirthDateChange(null)
                    }
                )
            }
        }

        RenokoTextField(
            label = "Or enter your age in years (optional)",
            value = ageInput,
            onValueChange = { raw ->
                val digits = raw.filter(Char::isDigit).take(3)
                ageInput = digits
                val parsed = digits.toIntOrNull()
                if (parsed != null && parsed in 1..120) {
                    onBirthDateChange(ProfileDetailsHelper.birthDateFromAge(parsed, today))
                } else if (digits.isEmpty()) {
                    onBirthDateChange(null)
                }
            },
            placeholder = "For example, 45",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            inputTestTag = "profile_age_input"
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Sex (optional)",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurface
            )
            val sexOptions = listOf("female" to "Female", "male" to "Male", "other" to "Other", null to "Skip")
            val selectedSexIdx = sexOptions.indexOfFirst { it.first == sex }.takeIf { it >= 0 } ?: 3
            RenokoSegmentedControl(
                options = sexOptions.map { it.second },
                selectedIndex = selectedSexIdx,
                onSelect = { idx -> onSexChange(sexOptions[idx].first) },
                testTagPrefix = "profile_sex_option"
            )
            Text(
                text = "Shown on the summary you share with your doctor. Skip if you prefer not to say.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant
            )
        }
    }
}

/** Figma BottomSheet for Light / Dark / Same as phone appearance. */
@Composable
fun AppearancePickerDialog(
    selectedMode: AppearanceMode,
    onPick: (AppearanceMode) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalRenokoColors.current
    val descriptions = mapOf(
        AppearanceMode.SYSTEM to "Match your phone setting",
        AppearanceMode.LIGHT to "Always light background",
        AppearanceMode.DARK to "Always dark background"
    )
    RenokoBottomSheet(title = "Appearance", onDismiss = onDismiss) {
        RenokoCard {
            AppearanceMode.entries.forEachIndexed { idx, mode ->
                val selected = mode == selectedMode
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 56.dp)
                        .clickable {
                            onPick(mode)
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (mode == AppearanceMode.SYSTEM) "Same as phone" else mode.label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = descriptions[mode].orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (selected) {
                        Icon(
                            imageVector = RenokoIcons.Check,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                if (idx < AppearanceMode.entries.lastIndex) {
                    HorizontalDivider(color = ext.divider)
                }
            }
        }
        RenokoButton(
            label = "Cancel",
            variant = RenokoButtonStyle.TEXT,
            block = true,
            onClick = onDismiss
        )
    }
}

/** Real 7-day summary bottom sheet opened from Today ("Your week") and Vitals ("See your week"). */
@Composable
fun WeekSummarySheet(
    uiState: RenokoUiState,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    val takenToday = uiState.todaySchedule.count { it.status == DoseStatus.TAKEN }
    val totalToday = uiState.todaySchedule.size
    val sevenDaysAgo = System.currentTimeMillis() - 7L * 24L * 3600L * 1000L
    val weekVitals = uiState.vitals.count {
        (it.measuredAt?.toDate()?.time ?: System.currentTimeMillis()) >= sevenDaysAgo
    }

    RenokoBottomSheet(title = "Your week", onDismiss = onDismiss) {
        RenokoCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Medicines today",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (totalToday > 0) "$takenToday of $totalToday doses taken today" else "${uiState.medicines.size} active medicines",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (totalToday > 0) {
                    RenokoProgressBar(progress = takenToday.toFloat() / totalToday.toFloat())
                }
            }
        }

        RenokoCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Vitals logged (last 7 days)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "$weekVitals ${if (weekVitals == 1) "reading" else "readings"} saved",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        RenokoButton(
            label = "Share summary with doctor",
            icon = RenokoIcons.Share,
            block = true,
            onClick = {
                onShare()
                onDismiss()
            }
        )
        RenokoButton(
            label = "Close",
            variant = RenokoButtonStyle.TEXT,
            block = true,
            onClick = onDismiss
        )
    }
}

enum class LegalDocumentType(val title: String) {
    TERMS("Terms of Use"),
    PRIVACY("Privacy Policy")
}

/** In-app legal sheet for Terms of Use and Privacy Policy (accessible from Welcome, Consent, Email, and Profile). */
@Composable
fun LegalDocumentSheet(
    documentType: LegalDocumentType,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sections: List<Pair<String, String>> = when (documentType) {
        LegalDocumentType.TERMS -> listOf(
            "1. General health guidance only" to
                "Renoko helps you organize medicines, check-ups, and vital readings, and offers general health information. Renoko does not diagnose, treat, cure, or prevent medical conditions and does not replace a licensed clinician.",
            "2. Emergencies" to
                "Never delay seeking urgent care because of something you read in Renoko. In an emergency, call your local emergency number right away.",
            "3. Eligibility & account" to
                "You must be 18 or older to create a Renoko account. Keep your device and sign-in method secure, and double-check all scanned prescriptions and reminder times against your pharmacy label.",
            "4. Optional AI features" to
                "AI health chat and prescription scanning are optional. AI output can contain mistakes—always verify medicine names, doses, and schedules before taking or saving them."
        )
        LegalDocumentType.PRIVACY -> listOf(
            "1. What Renoko stores" to
                "When you sign in, Renoko saves your profile details (optional first name, birthday, sex, region), medicines, dose history, appointments, vital readings, and emergency medical info privately under your account.",
            "2. Offline emergency number" to
                "Your selected region and any custom emergency number are stored locally on your device so emergency dialing and first-aid guides work without internet access.",
            "3. How AI uses your data" to
                "AI help is off until you turn it on. When enabled, Ask Renoko sends your question and a de-identified summary of your health logs to an AI service to answer you. Your name, email address, and emergency contacts are never sent.",
            "4. Prescription photos" to
                "Photos you take or choose for prescription scanning are used only to extract medicine details for your review and are not stored permanently by Renoko.",
            "5. Your control" to
                "You can edit or clear your personal details, turn off AI help anytime in Profile under Privacy, or sign out on this device whenever you choose."
        )
    }

    RenokoBottomSheet(
        title = documentType.title,
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 420.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            sections.forEach { (heading, body) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = heading,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }
        RenokoButton(
            label = "Close",
            block = true,
            onClick = onDismiss,
            modifier = Modifier.testTag("legal_sheet_close_button")
        )
    }
}
