package com.renoko.app.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.renoko.app.notifications.KIND_CHECKUP
import com.renoko.app.notifications.KIND_MEDICINE
import com.renoko.app.notifications.RenokoReminderScheduler
import com.renoko.app.ui.components.RenokoBanner
import com.renoko.app.ui.components.RenokoBannerKind
import com.renoko.app.ui.components.RenokoButton
import com.renoko.app.ui.components.RenokoButtonStyle
import com.renoko.app.ui.components.RenokoCard
import com.renoko.app.ui.components.RenokoIcons
import com.renoko.app.ui.components.RenokoListRow
import com.renoko.app.ui.components.SectionHeader
import com.renoko.app.ui.theme.LocalRenokoColors

private fun openAppNotificationSettings(context: Context) {
    val notificationSettingsIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val detailsIntent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.fromParts("package", context.packageName, null)
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(notificationSettingsIntent) }
        .onFailure { runCatching { context.startActivity(detailsIntent) } }
}

private fun openExactAlarmSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val exactAlarmIntent = Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.fromParts("package", context.packageName, null)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(exactAlarmIntent) }
            .onFailure { openAppNotificationSettings(context) }
    } else {
        openAppNotificationSettings(context)
    }
}

private fun buildRingtonePickerIntent(context: Context): Intent {
    val currentUri = RenokoReminderScheduler.resolveRingtoneUri(context)
    val defaultRingtone = runCatching {
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }.getOrNull()
    return Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(
            RingtoneManager.EXTRA_RINGTONE_TYPE,
            RingtoneManager.TYPE_RINGTONE or RingtoneManager.TYPE_ALARM
        )
        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Choose reminder ringtone")
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        if (defaultRingtone != null) {
            putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, defaultRingtone)
        }
        if (currentUri != null) {
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
        }
    }
}

/**
 * Figma "profile / notifications" matching src/features/profile/notifications-screen.tsx.
 * Manages Android 13+ POST_NOTIFICATIONS permission, Android 12+ exact alarm timing,
 * ringtone & vibration alert settings, test triggers for both medicines and check-ups,
 * lock-screen privacy explanation, and snooze guidance.
 */
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenMedicines: () -> Unit,
    onSyncRemindersNow: () -> Int,
    onOpenCheckups: () -> Unit = {}
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationsEnabled by remember {
        mutableStateOf(RenokoReminderScheduler.hasNotificationPermission(context))
    }
    var exactAlarmsAllowed by remember {
        mutableStateOf(RenokoReminderScheduler.canScheduleExactAlarms(context))
    }
    var scheduledCount by remember {
        mutableIntStateOf(RenokoReminderScheduler.getScheduledAlarmCount(context))
    }
    var alertSettings by remember {
        mutableStateOf(RenokoReminderScheduler.getAlertSettings(context))
    }
    var ringtoneLabel by remember(alertSettings.ringtoneUri) {
        mutableStateOf(RenokoReminderScheduler.getRingtoneDisplayName(context, alertSettings))
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var testNotice by remember { mutableStateOf<String?>(null) }
    var testAlertActive by remember { mutableStateOf(false) }

    val refreshStatus: () -> Unit = {
        val granted = RenokoReminderScheduler.hasNotificationPermission(context)
        notificationsEnabled = granted
        exactAlarmsAllowed = RenokoReminderScheduler.canScheduleExactAlarms(context)
        alertSettings = RenokoReminderScheduler.getAlertSettings(context)
        ringtoneLabel = RenokoReminderScheduler.getRingtoneDisplayName(context, alertSettings)
        scheduledCount = if (granted) {
            onSyncRemindersNow()
        } else {
            0
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedOnce = false
            notificationsEnabled = true
            scheduledCount = onSyncRemindersNow()
            testNotice = "Reminders are on. Your phone will ring and vibrate when a medicine or check-up is due."
        } else {
            permissionDeniedOnce = true
            notificationsEnabled = RenokoReminderScheduler.hasNotificationPermission(context)
            scheduledCount = 0
        }
    }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val pickedUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            val updated = RenokoReminderScheduler.updateAlertSettings(
                context = context,
                ringtoneUri = pickedUri?.toString()
            )
            alertSettings = updated
            ringtoneLabel = RenokoReminderScheduler.getRingtoneDisplayName(context, updated)
            testNotice = "Ringtone updated to $ringtoneLabel."
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(cs.background)
            .testTag("notifications_screen"),
        contentPadding = PaddingValues(start = 17.dp, end = 17.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("notifications_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = cs.onBackground
                    )
                }
                Text(
                    text = "Notifications",
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onBackground
                )
            }
        }

        item {
            RenokoCard(modifier = Modifier.testTag("notifications_status_card")) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (notificationsEnabled) RenokoIcons.CheckCircle else RenokoIcons.Alert,
                            contentDescription = null,
                            tint = if (notificationsEnabled) ext.success else ext.warning,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = if (notificationsEnabled) "Reminders are on" else "Reminders are off",
                            style = MaterialTheme.typography.titleLarge,
                            color = if (notificationsEnabled) ext.success else cs.onSurface
                        )
                    }

                    Text(
                        text = when {
                            notificationsEnabled && scheduledCount > 0 ->
                                "Renoko has $scheduledCount upcoming medicine or check-up ${if (scheduledCount == 1) "reminder" else "reminders"} scheduled on this phone. It will ring and vibrate even when the app is closed."
                            notificationsEnabled ->
                                "Renoko will ring with your chosen ringtone and vibrate when it is time for a medicine or check-up, even when the app is closed."
                            permissionDeniedOnce ->
                                "Notifications are blocked in your phone settings. Open phone settings and turn on notifications for Renoko."
                            else ->
                                "Turn on notifications so Renoko can ring and vibrate for your medicines and check-ups even when the app is closed."
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )

                    if (!notificationsEnabled) {
                        RenokoButton(
                            label = "Turn on reminders",
                            icon = RenokoIcons.Bell,
                            block = true,
                            onClick = {
                                testNotice = null
                                RenokoReminderScheduler.ensureNotificationChannel(context)
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permissionDeniedOnce) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    openAppNotificationSettings(context)
                                }
                            },
                            modifier = Modifier.testTag("notifications_enable_button")
                        )
                    } else {
                        RenokoButton(
                            label = "Test medicine reminder",
                            icon = RenokoIcons.Bell,
                            block = true,
                            onClick = {
                                val sent = RenokoReminderScheduler.showTestReminderNotification(
                                    context = context,
                                    kind = KIND_MEDICINE
                                )
                                testAlertActive = sent
                                testNotice = if (sent) {
                                    "Test medicine alert ringing — tap Stop below or on the notification."
                                } else {
                                    "Could not post notification. Check phone settings below."
                                }
                            },
                            modifier = Modifier.testTag("notifications_test_button")
                        )
                        RenokoButton(
                            label = "Test check-up reminder",
                            icon = RenokoIcons.Calendar,
                            variant = RenokoButtonStyle.OUTLINED,
                            block = true,
                            onClick = {
                                val sent = RenokoReminderScheduler.showTestReminderNotification(
                                    context = context,
                                    kind = KIND_CHECKUP
                                )
                                testAlertActive = sent
                                testNotice = if (sent) {
                                    "Test check-up alert ringing — tap Stop below or on the notification."
                                } else {
                                    "Could not post notification. Check phone settings below."
                                }
                            },
                            modifier = Modifier.testTag("notifications_test_checkup_button")
                        )
                        if (testAlertActive) {
                            RenokoButton(
                                label = "Stop test alert",
                                icon = RenokoIcons.Stop,
                                variant = RenokoButtonStyle.DANGER,
                                block = true,
                                onClick = {
                                    RenokoReminderScheduler.stopTestReminderNotification(context)
                                    testAlertActive = false
                                    testNotice = "Test alert stopped."
                                },
                                modifier = Modifier.testTag("notifications_stop_test_button")
                            )
                        }
                    }

                    if (notificationsEnabled && !exactAlarmsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        RenokoBanner(
                            text = "Allow exact reminder times so Android does not delay your medicine or check-up ringtone while your screen is locked.",
                            kind = RenokoBannerKind.WARNING
                        )
                        RenokoButton(
                            label = "Allow exact reminder times",
                            icon = RenokoIcons.Clock,
                            variant = RenokoButtonStyle.OUTLINED,
                            block = true,
                            onClick = { openExactAlarmSettings(context) },
                            modifier = Modifier.testTag("notifications_exact_alarm_button")
                        )
                    }

                    RenokoButton(
                        label = "Open phone settings",
                        variant = RenokoButtonStyle.OUTLINED,
                        block = true,
                        onClick = { openAppNotificationSettings(context) },
                        modifier = Modifier.testTag("notifications_open_settings_button")
                    )

                    if (testNotice != null) {
                        RenokoBanner(
                            text = testNotice!!,
                            kind = RenokoBannerKind.INFO
                        )
                    }
                }
            }
        }

        item { SectionHeader("Ringtone & vibration") }

        item {
            RenokoCard(modifier = Modifier.testTag("notifications_sound_vibrate_card")) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    RenokoListRow(
                        icon = RenokoIcons.Volume,
                        title = "Reminder ringtone",
                        subtitle = ringtoneLabel,
                        showDivider = true,
                        onClick = {
                            runCatching {
                                ringtonePickerLauncher.launch(buildRingtonePickerIntent(context))
                            }.onFailure {
                                openAppNotificationSettings(context)
                            }
                        },
                        modifier = Modifier.testTag("notifications_ringtone_row")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Vibrate phone",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = "Pulse vibration pattern when a medicine or check-up reminder rings",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alertSettings.vibrateEnabled,
                            onCheckedChange = { enabled ->
                                alertSettings = RenokoReminderScheduler.updateAlertSettings(
                                    context = context,
                                    vibrateEnabled = enabled
                                )
                            },
                            modifier = Modifier.testTag("notifications_vibrate_switch")
                        )
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = cs.outlineVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Ring until dismissed",
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = "Keep playing ringtone and vibrating until you tap Stop, Snooze, or open it",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = alertSettings.keepRingingUntilDismissed,
                            onCheckedChange = { enabled ->
                                alertSettings = RenokoReminderScheduler.updateAlertSettings(
                                    context = context,
                                    keepRingingUntilDismissed = enabled
                                )
                            },
                            modifier = Modifier.testTag("notifications_keep_ringing_switch")
                        )
                    }
                }
            }
        }

        item { SectionHeader("Which reminders ring") }

        item {
            RenokoCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    RenokoListRow(
                        icon = RenokoIcons.Pill,
                        title = "Medicines",
                        subtitle = "Turn dose reminders on or off for each medicine",
                        showDivider = true,
                        onClick = onOpenMedicines,
                        modifier = Modifier.testTag("notifications_medicines_row")
                    )
                    RenokoListRow(
                        icon = RenokoIcons.Calendar,
                        title = "Check-ups",
                        subtitle = "Set reminder alerts before each doctor visit",
                        showDivider = false,
                        onClick = onOpenCheckups,
                        modifier = Modifier.testTag("notifications_checkups_row")
                    )
                }
            }
        }

        item { SectionHeader("On the lock screen") }

        item {
            RenokoCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = RenokoIcons.Lock,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "“You have a reminder”",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface
                        )
                    }
                    Text(
                        text = "To keep your health private, reminders never show the medicine name, dose, or clinic on your lock screen. Open Renoko to see what is due.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        item { SectionHeader("Snooze & stop") }

        item {
            Text(
                text = "When a reminder rings, tap Stop to silence it or Snooze 10 min right from the notification to be alerted again in 10 minutes. Your reminders automatically restore if your phone restarts.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
