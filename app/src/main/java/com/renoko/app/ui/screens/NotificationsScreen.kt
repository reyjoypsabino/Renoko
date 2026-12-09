package com.renoko.app.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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

/**
 * Figma "profile / notifications" matching src/features/profile/notifications-screen.tsx.
 * Manages Android 13+ POST_NOTIFICATIONS runtime permission, live scheduled background alarm count,
 * test notification trigger, lock-screen privacy explanation, and snooze guidance.
 */
@Composable
fun NotificationsScreen(
    onBack: () -> Unit,
    onOpenMedicines: () -> Unit,
    onSyncRemindersNow: () -> Int
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val ext = LocalRenokoColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var notificationsEnabled by remember {
        mutableStateOf(RenokoReminderScheduler.hasNotificationPermission(context))
    }
    var scheduledCount by remember {
        mutableIntStateOf(RenokoReminderScheduler.getScheduledAlarmCount(context))
    }
    var permissionDeniedOnce by remember { mutableStateOf(false) }
    var testNotice by remember { mutableStateOf<String?>(null) }

    val refreshStatus: () -> Unit = {
        val granted = RenokoReminderScheduler.hasNotificationPermission(context)
        notificationsEnabled = granted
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
            testNotice = "Reminders are on. You will be notified even when Renoko is closed."
        } else {
            permissionDeniedOnce = true
            notificationsEnabled = RenokoReminderScheduler.hasNotificationPermission(context)
            scheduledCount = 0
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
                                "Renoko has $scheduledCount upcoming medicine or check-up ${if (scheduledCount == 1) "reminder" else "reminders"} scheduled on this phone and will notify you even when the app is closed."
                            notificationsEnabled ->
                                "Renoko can notify you when it is time for a medicine or check-up, even when the app is closed."
                            permissionDeniedOnce ->
                                "Notifications are blocked in your phone settings. Open phone settings and turn on notifications for Renoko."
                            else ->
                                "Turn on notifications so Renoko can remind you for medicines and check-ups even when the app is closed."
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
                            label = "Send test notification",
                            icon = RenokoIcons.Bell,
                            block = true,
                            onClick = {
                                val sent = RenokoReminderScheduler.showTestReminderNotification(context)
                                testNotice = if (sent) {
                                    "Test reminder sent — check your notification shade."
                                } else {
                                    "Could not post notification. Check phone settings below."
                                }
                            },
                            modifier = Modifier.testTag("notifications_test_button")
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

        item { SectionHeader("Which medicines remind you") }

        item {
            RenokoCard {
                RenokoListRow(
                    icon = RenokoIcons.Pill,
                    title = "Medicines",
                    subtitle = "Turn reminders on or off for each medicine",
                    showDivider = false,
                    onClick = onOpenMedicines,
                    modifier = Modifier.testTag("notifications_medicines_row")
                )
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

        item { SectionHeader("Snooze") }

        item {
            Text(
                text = "When a reminder arrives, open it and tap Snooze to be reminded again 10 minutes later. Your scheduled dose time stays the same, and reminders automatically restore if your phone restarts.",
                style = MaterialTheme.typography.bodyLarge,
                color = cs.onSurfaceVariant
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
