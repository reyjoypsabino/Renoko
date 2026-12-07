package com.renoko.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.renoko.app.R
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.EmergencyDirectory
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.ui.components.BirthdayAgeAndSexFields
import com.renoko.app.ui.components.LanguagePickerSheet
import com.renoko.app.ui.components.LegalDocumentSheet
import com.renoko.app.ui.components.LegalDocumentType
import com.renoko.app.ui.components.RegionPickerDialog
import com.renoko.app.ui.components.RenokoBanner
import com.renoko.app.ui.components.RenokoBannerKind
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoCheckboxRow
import com.renoko.app.ui.components.RenokoEmergencyPill
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoTextField
import kotlinx.coroutines.delay

@Composable
private fun OnboardingFrame(
    emergencyNumber: String,
    step: String? = null,
    title: String? = null,
    showEmergency: Boolean = true,
    centerContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
    ) {
        val minContentHeight = maxHeight
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minContentHeight)
                .padding(horizontal = 17.dp, vertical = 8.dp)
        ) {
            if (step != null || showEmergency) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (step != null) {
                        Text(
                            text = step,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Spacer(Modifier.size(1.dp))
                    }
                    if (showEmergency) {
                        RenokoEmergencyPill(emergencyNumber = emergencyNumber)
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (centerContent) {
                            Modifier.heightIn(min = (minContentHeight - 48.dp).coerceAtLeast(360.dp))
                        } else {
                            Modifier
                        }
                    )
                    .padding(top = if (centerContent) 0.dp else 16.dp, bottom = 24.dp),
                verticalArrangement = if (centerContent) {
                    Arrangement.spacedBy(16.dp, Alignment.CenterVertically)
                } else {
                    Arrangement.spacedBy(16.dp)
                },
                horizontalAlignment = if (centerContent) Alignment.CenterHorizontally else Alignment.Start
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = if (centerContent) TextAlign.Center else TextAlign.Start,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                content()
            }
        }
    }
}

/** Exact Figma "welcome / consent" (64:278) with tappable Terms and Privacy Policy links. */
@Composable
fun OnboardingConsentScreen(
    emergencyNumber: String,
    initialAiConsent: Boolean,
    errorMessage: String? = null,
    onContinue: (aiConsent: Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var termsChecked by remember { mutableStateOf(false) }
    var storageChecked by remember { mutableStateOf(false) }
    var aiChecked by remember(initialAiConsent) { mutableStateOf(initialAiConsent) }
    var triedContinue by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    val missingRequired = !termsChecked || !storageChecked

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) busy = false
    }

    OnboardingFrame(
        emergencyNumber = emergencyNumber,
        step = "Step 1 of 2",
        title = "Before you start"
    ) {
        RenokoBanner(
            kind = RenokoBannerKind.INFO,
            icon = RenokoIcons.Shield,
            text = "Renoko gives general health guidance. It does not diagnose, and it does not replace a doctor. In an emergency, call $emergencyNumber."
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RenokoCheckboxRow(
                checked = termsChecked,
                onCheckedChange = { termsChecked = it },
                label = "I am 18 or older, and I agree to the Terms and Privacy Policy.",
                modifier = Modifier.testTag("consent_terms_checkbox")
            )
            Row(
                modifier = Modifier.padding(start = 36.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Read Terms",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clickable { activeLegalDoc = LegalDocumentType.TERMS }
                        .padding(vertical = 10.dp)
                        .testTag("consent_read_terms_link")
                )
                Text(
                    text = "Read Privacy Policy",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .clickable { activeLegalDoc = LegalDocumentType.PRIVACY }
                        .padding(vertical = 10.dp)
                        .testTag("consent_read_privacy_link")
                )
            }
            RenokoCheckboxRow(
                checked = storageChecked,
                onCheckedChange = { storageChecked = it },
                label = "I agree that Renoko saves my health information (medicines, check-ups, readings) in my account.",
                modifier = Modifier.testTag("consent_storage_checkbox")
            )
        }

        RenokoCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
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
                        text = "Prescription photos and your questions are sent securely to an AI service to answer you. You can turn this off in Settings. Optional.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                }
                Switch(
                    checked = aiChecked,
                    onCheckedChange = { aiChecked = it },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = cs.primary,
                        checkedThumbColor = cs.surface,
                        uncheckedTrackColor = cs.outline.copy(alpha = 0.35f),
                        uncheckedThumbColor = cs.surface
                    ),
                    modifier = Modifier.testTag("consent_ai_switch")
                )
            }
        }

        if (triedContinue && missingRequired) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = RenokoIcons.Alert,
                    contentDescription = null,
                    tint = cs.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Tick both boxes to continue. The AI switch is optional.",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.error
                )
            }
        }

        if (errorMessage != null) {
            RenokoBanner(text = errorMessage, kind = RenokoBannerKind.WARNING)
        }

        RenokoButton(
            label = "Continue",
            block = true,
            busy = busy,
            onClick = {
                triedContinue = true
                if (!missingRequired) {
                    busy = true
                    onContinue(aiChecked)
                }
            },
            modifier = Modifier.testTag("consent_continue_button")
        )
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            documentType = doc,
            onDismiss = { activeLegalDoc = null }
        )
    }
}

/** Exact Figma "welcome / name" (64:308) with optional birthday/age, sex, region, and custom emergency number. */
@Composable
fun OnboardingDetailsScreen(
    initialFirstName: String,
    initialRegionCode: String,
    initialCustomEmergencyNumber: String? = null,
    initialBirthDate: String? = null,
    initialSex: String? = null,
    selectedLanguage: AppLanguage = AppLanguage.EN,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    getCustomNumberForRegion: (String) -> String? = { null },
    errorMessage: String? = null,
    onBack: () -> Unit,
    onContinue: (
        firstName: String,
        regionCode: String,
        customEmergencyNumber: String?,
        birthDate: String?,
        sex: String?
    ) -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    var firstName by remember(initialFirstName) { mutableStateOf(initialFirstName) }
    var birthDate by remember(initialBirthDate) { mutableStateOf(initialBirthDate) }
    var sex by remember(initialSex) { mutableStateOf(initialSex) }
    var regionCode by remember(initialRegionCode) { mutableStateOf(initialRegionCode) }
    var customNumber by remember(initialCustomEmergencyNumber) { mutableStateOf(initialCustomEmergencyNumber.orEmpty()) }
    var customNumberError by remember { mutableStateOf<String?>(null) }
    var pickingRegion by remember { mutableStateOf(false) }
    var pickingLanguage by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(errorMessage) {
        if (errorMessage != null) busy = false
    }

    val standardNumber = EmergencyDirectory.emergencyNumberFor(regionCode)
    val effectiveNumber = customNumber.trim().takeIf { it.isNotBlank() } ?: standardNumber
    val currentRegionName = EmergencyDirectory.regionNameFor(regionCode)

    OnboardingFrame(
        emergencyNumber = effectiveNumber,
        step = "Step 2 of 2",
        title = "A few quick details"
    ) {
        RenokoTextField(
            label = "What should we call you? (optional)",
            value = firstName,
            onValueChange = { firstName = it },
            placeholder = "First name",
            inputTestTag = "onboarding_first_name_input"
        )

        BirthdayAgeAndSexFields(
            birthDateIso = birthDate,
            onBirthDateChange = { birthDate = it },
            sex = sex,
            onSexChange = { sex = it }
        )

        RenokoCard(
            modifier = Modifier
                .clickable { pickingLanguage = true }
                .testTag("onboarding_language_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = RenokoIcons.Globe,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.languageLabel,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (selectedLanguage.nativeName == selectedLanguage.englishName) {
                            selectedLanguage.nativeName
                        } else {
                            "${selectedLanguage.nativeName} · ${selectedLanguage.englishName}"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = RenokoIcons.ChevronRight,
                    contentDescription = strings.chooseLanguageTitle,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        RenokoCard(
            modifier = Modifier
                .clickable { pickingRegion = true }
                .testTag("onboarding_region_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = RenokoIcons.MapPin,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = currentRegionName,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (customNumber.isNotBlank()) {
                            "Custom emergency number $effectiveNumber (Standard: $standardNumber)"
                        } else {
                            "Emergency number $standardNumber"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = RenokoIcons.ChevronRight,
                    contentDescription = "Change region",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        RenokoTextField(
            label = "Custom emergency number (optional)",
            value = customNumber,
            onValueChange = {
                customNumber = it
                customNumberError = null
            },
            placeholder = "Standard for $currentRegionName: $standardNumber",
            error = customNumberError,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            inputTestTag = "onboarding_custom_emergency_input"
        )

        if (customNumber.isNotBlank()) {
            RenokoButton(
                label = "Use the standard number ($standardNumber)",
                variant = RenokoButtonStyle.OUTLINED,
                block = true,
                onClick = {
                    customNumber = ""
                    customNumberError = null
                }
            )
        }

        Text(
            text = "We use your region to show the right emergency number. It is saved on this device, so it works without a signal. Check that it is correct.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (errorMessage != null) {
            RenokoBanner(text = errorMessage, kind = RenokoBannerKind.WARNING)
        }

        RenokoButton(
            label = "Continue",
            block = true,
            busy = busy,
            onClick = {
                val trimmedCustom = customNumber.trim()
                if (trimmedCustom.isNotEmpty()) {
                    val err = EmergencyDirectory.emergencyNumberError(trimmedCustom)
                    if (err != null) {
                        customNumberError = err
                        return@RenokoButton
                    }
                    val cleaned = EmergencyDirectory.cleanEmergencyNumber(trimmedCustom)
                    busy = true
                    onContinue(
                        firstName.trim(),
                        regionCode,
                        if (cleaned == standardNumber) null else cleaned,
                        birthDate,
                        sex
                    )
                } else {
                    busy = true
                    onContinue(firstName.trim(), regionCode, null, birthDate, sex)
                }
            },
            modifier = Modifier.testTag("details_continue_button")
        )
    }

    if (pickingRegion) {
        RegionPickerDialog(
            selectedCode = regionCode,
            customEmergencyNumber = customNumber.trim().takeIf { it.isNotBlank() },
            onPick = { newCode ->
                regionCode = newCode
                customNumber = getCustomNumberForRegion(newCode).orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onSaveCustomNumber = { custom ->
                customNumber = custom.orEmpty()
                customNumberError = null
                pickingRegion = false
            },
            onDismiss = { pickingRegion = false }
        )
    }

    if (pickingLanguage) {
        LanguagePickerSheet(
            selectedLanguage = selectedLanguage,
            onSelect = onSelectLanguage,
            onDismiss = { pickingLanguage = false }
        )
    }
}

/** Exact Figma "welcome / done" (64:336): "You are all set". */
@Composable
fun OnboardingDoneScreen(
    onFinish: () -> Unit
) {
    BackHandler { /* Stay on completion screen until Go to Today is tapped */ }

    var busy by remember { mutableStateOf(false) }
    val pop = remember { Animatable(0f) }
    val sway = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        pop.animateTo(1f, animationSpec = spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessLow))
        delay(120)
        repeat(3) {
            sway.animateTo(-6f, animationSpec = tween(160))
            sway.animateTo(6f, animationSpec = tween(160))
        }
        sway.animateTo(0f, animationSpec = tween(160))
    }

    OnboardingFrame(
        emergencyNumber = "911",
        showEmergency = false,
        centerContent = true
    ) {
        Box(
            modifier = Modifier
                .height(200.dp)
                .alpha(pop.value)
                .scale(0.6f + 0.4f * pop.value)
                .rotate(sway.value),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
            Image(
                painter = painterResource(R.drawable.mascot_ai),
                contentDescription = "Renoko mascot celebrating",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 171.dp, height = 200.dp)
            )
        }

        Text(
            text = "You are all set",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Text(
            text = "Next, add your first medicine or check-up. Renoko will remind you.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(Modifier.height(8.dp))

        RenokoButton(
            label = "Go to Today",
            block = true,
            busy = busy,
            onClick = {
                busy = true
                onFinish()
            },
            modifier = Modifier.testTag("onboarding_finish_button")
        )
    }
}
