package com.renoko.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.renoko.app.R
import com.renoko.app.data.AppLanguage
import com.renoko.app.data.LocalAppStrings
import com.renoko.app.ui.components.EmergencyCard
import com.renoko.app.ui.components.LanguageChipButton
import com.renoko.app.ui.components.LanguagePickerSheet
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoEmergencyPill
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.theme.LocalRenokoColors
import com.renoko.app.viewmodel.ChatMessage
import com.renoko.app.viewmodel.RenokoUiState
import com.renoko.app.viewmodel.buildFollowUpPrompts
import com.renoko.app.viewmodel.buildPersonalizedStarters

/** Exact Figma "chat / starters" (20:216) and "chat / redflag" matching src/features/ask/ask-screen.tsx, enhanced with personalized health guidance and multilingual voice/chat support. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskScreen(
    uiState: RenokoUiState,
    waterGlasses: Int,
    messages: List<ChatMessage>,
    isBusy: Boolean,
    emergencyNumber: String,
    regionName: String,
    regionCode: String,
    customNumberActive: Boolean,
    selectedLanguage: AppLanguage = AppLanguage.EN,
    onSelectLanguage: (AppLanguage) -> Unit = {},
    onRegionChanged: (String) -> Unit,
    onCustomNumberChanged: (String?) -> Unit = {},
    onSend: (String) -> Unit,
    onClearChat: () -> Unit,
    onUrgentTap: () -> Unit,
    onAcceptConsent: (promptId: String, pendingQuestion: String) -> Unit,
    onDeclineConsent: (promptId: String) -> Unit
) {
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current
    val listState = rememberLazyListState()
    var inputText by rememberSaveable { mutableStateOf("") }
    var showLanguagePicker by remember { mutableStateOf(false) }
    val voice = rememberAskVoiceController(
        language = selectedLanguage,
        onSpokenQuestion = { spoken ->
            if (!isBusy) {
                inputText = ""
                onSend(spoken)
            } else {
                inputText = spoken
            }
        }
    )

    val personalizedStarters = remember(uiState.medicines, uiState.todaySchedule, uiState.vitals, uiState.appointments, waterGlasses) {
        buildPersonalizedStarters(uiState, waterGlasses)
    }
    val followUps = remember(messages, uiState.medicines, uiState.vitals) {
        buildFollowUpPrompts(messages, uiState)
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.let { (it as? ChatMessage.Assistant)?.text?.length }) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(listState.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        // Figma "Navigation/Chat header"
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 17.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Renoko",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    modifier = Modifier.weight(1f)
                )
                LanguageChipButton(
                    language = selectedLanguage,
                    onClick = { showLanguagePicker = true },
                    modifier = Modifier.testTag("ask_language_button")
                )
                RenokoEmergencyPill(emergencyNumber = emergencyNumber)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.askDisclaimer,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (messages.isNotEmpty()) {
                    Surface(
                        onClick = {
                            if (!isBusy) {
                                voice.stopListening()
                                voice.stopSpeaking()
                                onClearChat()
                            }
                        },
                        enabled = !isBusy,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("ask_new_chat_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = RenokoIcons.Refresh,
                                contentDescription = strings.newChat,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = strings.newChat,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }

        // Conversation feed
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 17.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item(key = "ask_mascot") {
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(R.drawable.mascot_ai),
                            contentDescription = "Renoko AI companion",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(width = 144.dp, height = 168.dp)
                        )
                    }
                }
            }

            item(key = "ask_greeting") {
                RenokoChatBubble(text = strings.askGreeting)
            }

            if (messages.isEmpty()) {
                item(key = "ask_personalized_starters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.guidedForYou,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            personalizedStarters.forEach { starter ->
                                Surface(
                                    onClick = { if (!isBusy) onSend(starter.prompt) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("guided_starter_${starter.label.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = RenokoIcons.Sparkle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = starter.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "ask_starters") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = strings.commonSymptoms,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            strings.symptomStarters.forEachIndexed { idx, label ->
                                Surface(
                                    onClick = { if (!isBusy) onSend(label) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 44.dp)
                                        .testTag("starter_chip_$idx")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { message ->
                when (message) {
                    is ChatMessage.User -> UserChatBubble(message.text)
                    is ChatMessage.Assistant -> RenokoChatBubble(
                        text = message.text,
                        note = message.basedOn,
                        isStreaming = message.isStreaming,
                        isSpeaking = voice.speakingMessageId == message.id,
                        listenButtonTag = "ask_listen_button_${message.id}",
                        onToggleSpeak = if (!message.isStreaming && message.text.isNotBlank()) {
                            { voice.toggleSpeak(message.id, message.text) }
                        } else null
                    )
                    is ChatMessage.Emergency -> EmergencyCard(
                        emergencyNumber = emergencyNumber,
                        regionName = regionName,
                        title = if (message.crisis) "You are not alone" else "This may be urgent",
                        crisis = message.crisis,
                        regionCode = regionCode,
                        customNumberActive = customNumberActive,
                        onRegionChanged = onRegionChanged,
                        onCustomNumberChanged = onCustomNumberChanged
                    )
                    is ChatMessage.ConsentPrompt -> ConsentPromptCard(
                        isBusy = isBusy,
                        onTurnOn = { onAcceptConsent(message.id, message.pendingQuestion) },
                        onDecline = { onDeclineConsent(message.id) }
                    )
                    is ChatMessage.ErrorBubble -> RenokoChatBubble(text = message.text)
                }
            }

            if (followUps.isNotEmpty() && !isBusy) {
                item(key = "ask_followups_${messages.size}") {
                    Column(
                        modifier = Modifier.padding(start = 40.dp, top = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = strings.suggestedFollowUps,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            followUps.forEach { chip ->
                                Surface(
                                    onClick = { onSend(chip.prompt) },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 40.dp)
                                        .testTag("followup_chip_${chip.label.lowercase().replace(" ", "_")}")
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = chip.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Figma "Chat/Composer"
        HorizontalDivider(color = ext.divider)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                onClick = onUrgentTap,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(2.dp, ext.critical),
                modifier = Modifier
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("ask_urgent_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = RenokoIcons.Alert,
                        contentDescription = null,
                        tint = ext.critical,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.thisFeelsUrgent,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (voice.isListening) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_listening_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Mic,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = strings.listening,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = voice.partialTranscript.ifBlank { strings.speakYourQuestion },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Surface(
                            onClick = { voice.stopListening() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("ask_stop_listening_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = strings.stop,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            voice.voiceError?.let { errText ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ask_voice_error_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.warning,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            onClick = { voice.dismissError() },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "OK",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(strings.askInputPlaceholder) },
                    maxLines = 3,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline
                    ),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (inputText.isNotBlank() && !isBusy) {
                                voice.stopListening()
                                onSend(inputText)
                                inputText = ""
                            }
                        }
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ask_input_field")
                )

                IconButton(
                    onClick = { voice.toggleListening() },
                    enabled = !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (voice.isListening) {
                            ext.critical
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        },
                        contentColor = if (voice.isListening) {
                            ext.onCritical
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ask_voice_button")
                ) {
                    Icon(
                        imageVector = if (voice.isListening) RenokoIcons.Stop else RenokoIcons.Mic,
                        contentDescription = if (voice.isListening) "Stop listening" else "Ask with voice",
                        modifier = Modifier.size(22.dp)
                    )
                }

                IconButton(
                    onClick = {
                        if (inputText.isNotBlank() && !isBusy) {
                            voice.stopListening()
                            onSend(inputText)
                            inputText = ""
                        }
                    },
                    enabled = inputText.isNotBlank() && !isBusy,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ask_send_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = RenokoIcons.Send,
                            contentDescription = "Send",
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }

    if (showLanguagePicker) {
        LanguagePickerSheet(
            selectedLanguage = selectedLanguage,
            onSelect = onSelectLanguage,
            onDismiss = { showLanguagePicker = false }
        )
    }
}

/** Figma "Chat/Chat bubble A" (Renoko with 32dp avatar at bottom-left, white surface, 16dp radius). */
@Composable
private fun RenokoChatBubble(
    text: String,
    note: String? = null,
    isStreaming: Boolean = false,
    isSpeaking: Boolean = false,
    listenButtonTag: String? = null,
    onToggleSpeak: (() -> Unit)? = null
) {
    val ext = LocalRenokoColors.current
    val strings = LocalAppStrings.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = 17.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        Image(
            painter = painterResource(R.drawable.mascot_avatar),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(32.dp)
                .clip(CircleShape)
        )
        Surface(
            modifier = Modifier.weight(1f),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, ext.divider)
        ) {
            Column(
                modifier = Modifier.padding(15.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (isStreaming && text == strings.thinking) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (!note.isNullOrBlank()) {
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onToggleSpeak != null) {
                    Surface(
                        onClick = onToggleSpeak,
                        shape = CircleShape,
                        color = if (isSpeaking) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .then(
                                if (listenButtonTag != null) Modifier.testTag(listenButtonTag) else Modifier
                            )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) RenokoIcons.Stop else RenokoIcons.Volume,
                                contentDescription = if (isSpeaking) strings.stop else strings.listen,
                                tint = if (isSpeaking) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSpeaking) strings.stop else strings.listen,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isSpeaking) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Figma "Chat/Chat bubble B" (user: primaryContainer fill, onPrimaryContainer text, 16dp radius). */
@Composable
private fun UserChatBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.widthIn(max = 300.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(15.dp)
            )
        }
    }
}

@Composable
private fun ConsentPromptCard(
    isBusy: Boolean,
    onTurnOn: () -> Unit,
    onDecline: () -> Unit
) {
    RenokoCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Turn on AI help?",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "To answer, Renoko sends your question and a short summary of your medicines, today's doses, readings, check-ups, allergies and conditions to an AI service. Your name, email and contacts are not sent.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "You can turn this off any time in Profile, under Privacy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RenokoButton(
                label = "Turn on AI help",
                block = true,
                busy = isBusy,
                onClick = onTurnOn,
                modifier = Modifier.testTag("accept_ai_consent_button")
            )
            RenokoButton(
                label = "Not now",
                variant = RenokoButtonStyle.TEXT,
                block = true,
                enabled = !isBusy,
                onClick = onDecline,
                modifier = Modifier.testTag("decline_ai_consent_button")
            )
        }
    }
}
