package com.renoko.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.renoko.app.R
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.firebase.EmailLinkResult
import com.renoko.app.firebase.completeEmailSignInLink
import com.renoko.app.firebase.isEmailSignInLink
import com.renoko.app.firebase.isValidEmail
import com.renoko.app.firebase.onGoogleSignInClicked
import com.renoko.app.firebase.sendEmailSignInLink
import com.renoko.app.ui.components.BrandHeart
import com.renoko.app.ui.components.LanguageChipButton
import com.renoko.app.ui.components.LanguagePickerSheet
import com.renoko.app.ui.components.LegalDocumentSheet
import com.renoko.app.ui.components.LegalDocumentType
import com.renoko.app.ui.components.RenokoBanner
import com.renoko.app.ui.components.RenokoBannerKind
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoEmergencyPill
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoTextField
import com.renoko.app.ui.theme.LocalRenokoColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Exact Figma "welcome / welcome" (64:129) with "sign-in options" (64:163) and Terms / Privacy Policy links. */
@Composable
fun WelcomeScreen(
    emergencyNumber: String,
    selectedLanguage: AppLanguage = AppLanguage.EN,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onAuthSuccess: () -> Unit,
    onContinueWithEmail: () -> Unit,
    onOpenEmergencyHelp: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }
    var showLanguagePicker by remember { mutableStateOf(false) }

    val heroIn = remember { Animatable(0f) }
    val contentIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { heroIn.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch {
            delay(120)
            contentIn.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Shared onboarding header: Language selector top-left, Emergency pill top-right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageChipButton(
                language = selectedLanguage,
                onClick = { showLanguagePicker = true },
                modifier = Modifier.testTag("welcome_language_button")
            )
            RenokoEmergencyPill(emergencyNumber = emergencyNumber)
        }

        // Hero glow + AI companion mascot (150dp circle, 120x140dp mascot)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .graphicsLayer {
                    val v = heroIn.value
                    alpha = v
                    val s = 0.85f + 0.15f * v
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer)
            )
            Image(
                painter = painterResource(R.drawable.mascot_ai),
                contentDescription = "Renoko mascot",
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(width = 120.dp, height = 140.dp)
            )
        }

        // BrandHeart + Renoko wordmark (28sp bold)
        val dpToPx = density.density
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val v = contentIn.value
                    alpha = v
                    translationY = (1f - v) * 12f * dpToPx
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BrandHeart(size = 30.dp)
            Spacer(Modifier.size(8.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontSize = 28.sp,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Text(
            text = strings.welcomeHeadline,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentIn.value }
        )

        // Exact 3 value points from Figma welcome-screen.tsx
        Column(
            modifier = Modifier.graphicsLayer { alpha = contentIn.value },
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            WelcomePointRow(
                icon = RenokoIcons.Bell,
                text = strings.welcomePointReminders
            )
            WelcomePointRow(
                icon = RenokoIcons.Scan,
                text = strings.welcomePointScan
            )
            WelcomePointRow(
                icon = RenokoIcons.Chat,
                text = strings.welcomePointEmergency
            )
        }

        // Exact Figma sign-in options: Outlined Google + "or" + Primary Email
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentIn.value }
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RenokoButton(
                label = strings.continueWithGoogle,
                variant = RenokoButtonStyle.OUTLINED,
                leadingContent = {
                    Image(
                        painter = painterResource(id = R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier
                            .size(20.dp)
                            .testTag("google_g_logo")
                    )
                },
                block = true,
                busy = isLoading,
                onClick = {
                    errorMessage = null
                    isLoading = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            isLoading = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            isLoading = false
                            errorMessage = msg
                        },
                        scope = scope,
                        onAuthCancelled = {
                            isLoading = false
                        }
                    )
                },
                modifier = Modifier.testTag("google_sign_in_button")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = ext.divider)
                Text(
                    text = "or",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = ext.divider)
            }

            RenokoButton(
                label = strings.continueWithEmail,
                icon = RenokoIcons.Mail,
                variant = RenokoButtonStyle.PRIMARY,
                block = true,
                enabled = !isLoading,
                onClick = onContinueWithEmail,
                modifier = Modifier.testTag("continue_with_email_button")
            )

            RenokoButton(
                label = strings.emergencyHelp,
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = onOpenEmergencyHelp,
                modifier = Modifier.testTag("welcome_emergency_button")
            )

            if (errorMessage != null) {
                RenokoBanner(
                    text = errorMessage!!,
                    kind = RenokoBannerKind.INFO
                )
            }
        }

        // Terms & Privacy Policy footer links matching Figma welcome-screen.tsx
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = contentIn.value },
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Terms",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { activeLegalDoc = LegalDocumentType.TERMS }
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("welcome_terms_link")
            )
            Text(
                text = "Privacy Policy",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { activeLegalDoc = LegalDocumentType.PRIVACY }
                    .padding(horizontal = 8.dp, vertical = 12.dp)
                    .testTag("welcome_privacy_link")
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            documentType = doc,
            onDismiss = { activeLegalDoc = null }
        )
    }

    if (showLanguagePicker) {
        LanguagePickerSheet(
            selectedLanguage = selectedLanguage,
            onSelect = onSelectLanguage,
            onDismiss = { showLanguagePicker = false }
        )
    }
}

/** Exact Figma "welcome / email" (64:179) and "welcome / email-error" (64:201). */
@Composable
fun WelcomeEmailScreen(
    emergencyNumber: String,
    initialEmail: String = "",
    onBack: () -> Unit,
    onEmailSent: (String) -> Unit,
    onAuthSuccess: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var email by remember(initialEmail) { mutableStateOf(initialEmail) }
    var error by remember { mutableStateOf<String?>(null) }
    var providerNotEnabledNotice by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var googleBusy by remember { mutableStateOf(false) }
    var activeLegalDoc by remember { mutableStateOf<LegalDocumentType?>(null) }

    fun submit() {
        val trimmed = email.trim()
        if (!isValidEmail(trimmed)) {
            error = "Enter an email like name@example.com."
            return
        }
        error = null
        providerNotEnabledNotice = null
        busy = true
        scope.launch {
            val result = sendEmailSignInLink(context, trimmed)
            busy = false
            when (result) {
                is EmailLinkResult.Sent -> onEmailSent(trimmed)
                is EmailLinkResult.ProviderNotEnabled -> providerNotEnabledNotice = result.message
                is EmailLinkResult.Failure -> error = result.message
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("welcome_email_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            RenokoEmergencyPill(emergencyNumber = emergencyNumber)
        }

        Text(
            text = "What is your email?",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Text(
            text = "We will email you a sign-in link. There is no password or code to remember.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        RenokoTextField(
            label = "Email",
            value = email,
            onValueChange = {
                email = it
                if (error != null) error = null
                if (providerNotEnabledNotice != null) providerNotEnabledNotice = null
            },
            placeholder = "name@example.com",
            error = error,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Send
            ),
            inputTestTag = "welcome_email_input"
        )

        RenokoButton(
            label = "Email me a link",
            block = true,
            busy = busy,
            enabled = !googleBusy,
            onClick = { submit() },
            modifier = Modifier.testTag("welcome_email_submit_button")
        )

        if (providerNotEnabledNotice != null) {
            RenokoBanner(
                text = providerNotEnabledNotice!!,
                kind = RenokoBannerKind.WARNING
            )
            RenokoButton(
                label = stringResource(R.string.sign_in_with_google),
                variant = RenokoButtonStyle.OUTLINED,
                leadingContent = {
                    Image(
                        painter = painterResource(id = R.drawable.ic_google_g),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                block = true,
                busy = googleBusy,
                onClick = {
                    googleBusy = true
                    onGoogleSignInClicked(
                        context = context,
                        credentialManager = credentialManager,
                        onAuthSuccess = {
                            googleBusy = false
                            onAuthSuccess()
                        },
                        onAuthError = { msg ->
                            googleBusy = false
                            error = msg
                        },
                        scope = scope,
                        onAuthCancelled = { googleBusy = false }
                    )
                },
                modifier = Modifier.testTag("email_fallback_google_button")
            )
        }

        Text(
            text = "By continuing you are asked to agree to our Terms and Privacy Policy on the next steps.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Terms",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { activeLegalDoc = LegalDocumentType.TERMS }
                    .padding(vertical = 12.dp)
                    .testTag("email_terms_link")
            )
            Text(
                text = "Privacy Policy",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                textDecoration = TextDecoration.Underline,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .clickable { activeLegalDoc = LegalDocumentType.PRIVACY }
                    .padding(vertical = 12.dp)
                    .testTag("email_privacy_link")
            )
        }
    }

    activeLegalDoc?.let { doc ->
        LegalDocumentSheet(
            documentType = doc,
            onDismiss = { activeLegalDoc = null }
        )
    }
}

/** Exact Figma "welcome / code" (64:227) adapted for Firebase passwordless email links. */
@Composable
fun WelcomeEmailSentScreen(
    emergencyNumber: String,
    initialEmail: String,
    incomingLink: String?,
    onBack: () -> Unit,
    onUseDifferentEmail: () -> Unit,
    onAuthSuccess: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var email by remember(initialEmail) { mutableStateOf(initialEmail) }
    var askEmail by remember(initialEmail, incomingLink) {
        mutableStateOf(initialEmail.isBlank() && !incomingLink.isNullOrBlank())
    }
    var secondsLeft by remember { mutableIntStateOf(if (initialEmail.isNotBlank()) 30 else 0) }
    var busy by remember { mutableStateOf(false) }
    var sentNotice by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showPasteLink by remember { mutableStateOf(false) }
    var manualLink by remember { mutableStateOf("") }
    var handledLink by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(secondsLeft) {
        if (secondsLeft > 0) {
            delay(1000L)
            secondsLeft -= 1
        }
    }

    fun finishWithLink(link: String, address: String) {
        if (!isValidEmail(address)) {
            askEmail = true
            error = "Enter the email address the link was sent to."
            return
        }
        if (!isEmailSignInLink(link)) {
            error = "This link is not a Renoko sign-in link. Ask for a new one."
            return
        }
        busy = true
        error = null
        scope.launch {
            val res = completeEmailSignInLink(address, link)
            busy = false
            res.onSuccess {
                onAuthSuccess()
            }.onFailure { err ->
                error = err.localizedMessage ?: "We could not sign you in. Check your connection and try again."
            }
        }
    }

    LaunchedEffect(incomingLink, email, askEmail) {
        if (!incomingLink.isNullOrBlank() && handledLink != incomingLink && email.isNotBlank() && !askEmail) {
            handledLink = incomingLink
            finishWithLink(incomingLink, email)
        }
    }

    val mm = secondsLeft / 60
    val ss = (secondsLeft % 60).toString().padStart(2, '0')

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 17.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("email_sent_back_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            RenokoEmergencyPill(emergencyNumber = emergencyNumber)
        }

        Text(
            text = "Check your email",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        if (askEmail) {
            Text(
                text = "To finish signing in, enter the email address the link was sent to.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RenokoTextField(
                label = "Email",
                value = email,
                onValueChange = {
                    email = it
                    error = null
                },
                placeholder = "name@example.com",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                inputTestTag = "email_sent_confirm_email_input"
            )
            RenokoButton(
                label = "Continue",
                block = true,
                busy = busy,
                onClick = {
                    val linkToUse = incomingLink ?: manualLink.trim()
                    if (linkToUse.isNotBlank()) {
                        askEmail = false
                        handledLink = linkToUse
                        finishWithLink(linkToUse, email)
                    }
                },
                modifier = Modifier.testTag("email_sent_confirm_button")
            )
        } else {
            Text(
                text = buildAnnotatedString {
                    append("We sent a sign-in link to ")
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    ) {
                        append(email.ifBlank { "your email" })
                    }
                    append(". Open the email on this phone and tap the link. It works for a limited time.")
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (busy && !askEmail) {
            Text(
                text = "Signing you in…",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (sentNotice != null && error == null) {
            RenokoBanner(text = sentNotice!!, kind = RenokoBannerKind.INFO)
        }

        if (error != null) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = RenokoIcons.Alert,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = error!!,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (!askEmail) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (secondsLeft > 0) {
                    Text(
                        text = "Send again in $mm:$ss",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        text = "Send a new link",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(enabled = email.isNotBlank() && !busy) {
                                scope.launch {
                                    busy = true
                                    error = null
                                    val res = sendEmailSignInLink(context, email)
                                    busy = false
                                    when (res) {
                                        is EmailLinkResult.Sent -> {
                                            secondsLeft = 30
                                            sentNotice = "We sent a new link. Use the newest email."
                                        }
                                        is EmailLinkResult.ProviderNotEnabled -> error = res.message
                                        is EmailLinkResult.Failure -> error = res.message
                                    }
                                }
                            }
                            .padding(vertical = 12.dp)
                            .testTag("email_resend_link_button")
                    )
                }

                Text(
                    text = "Use a different email",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onUseDifferentEmail() }
                        .padding(vertical = 12.dp)
                        .testTag("email_different_button")
                )
            }

            RenokoButton(
                label = if (showPasteLink) "Hide paste link" else "Have a sign-in link? Paste it here",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                onClick = { showPasteLink = !showPasteLink }
            )

            if (showPasteLink) {
                RenokoTextField(
                    label = "Sign-in link from email",
                    value = manualLink,
                    onValueChange = {
                        manualLink = it
                        error = null
                    },
                    placeholder = "https://...",
                    inputTestTag = "email_paste_link_input"
                )
                RenokoButton(
                    label = "Finish signing in",
                    block = true,
                    busy = busy,
                    enabled = manualLink.isNotBlank(),
                    onClick = { finishWithLink(manualLink.trim(), email) },
                    modifier = Modifier.testTag("email_finish_paste_button")
                )
            }
        }
    }
}

@Composable
private fun WelcomePointRow(
    icon: ImageVector,
    text: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 44.dp),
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
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f)
        )
    }
}
