package com.renoko.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.renoko.app.BuildConfig
import com.renoko.app.data.AppUpdateUiState
import com.renoko.app.ui.theme.LocalRenokoColors

fun appUpdateSummarySubtitle(
    state: AppUpdateUiState,
    installedVersion: String = BuildConfig.VERSION_NAME
): String = when (state) {
    is AppUpdateUiState.UpdateAvailable -> "New update ready · v${state.release.versionName}"
    is AppUpdateUiState.Checking -> "Checking GitHub Releases…"
    is AppUpdateUiState.UpToDate -> "Up to date · v$installedVersion"
    is AppUpdateUiState.Error -> "Could not check · Tap to retry"
    is AppUpdateUiState.NotConfigured -> "Version $installedVersion · Tap to connect GitHub"
    is AppUpdateUiState.Idle -> "Version $installedVersion · Tap to check"
}

@Composable
fun TodayUpdateBanner(
    state: AppUpdateUiState,
    onDownload: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val update = state as? AppUpdateUiState.UpdateAvailable
    val visible = update != null && !update.isDismissedForBanner

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
        modifier = modifier
    ) {
        if (update != null) {
            val release = update.release
            val previewNote = release.releaseNotes
                .lineSequence()
                .map { it.trim() }
                .firstOrNull { it.isNotBlank() && !it.startsWith("Download and tap") }
                ?: "A newer Renoko build is ready to install on your phone."

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("today_update_banner"),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = RenokoIcons.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "Update available · v${release.versionName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = previewNote,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RenokoButton(
                            label = "Download update",
                            icon = RenokoIcons.Download,
                            onClick = { onDownload(release.preferredDownloadUrl) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("today_update_download_button")
                        )
                        Surface(
                            onClick = onDismiss,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("today_update_dismiss_button")
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Later",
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
        }
    }
}

@Composable
fun AppUpdateSheet(
    state: AppUpdateUiState,
    installedVersion: String = BuildConfig.VERSION_NAME,
    installedBuild: Int = BuildConfig.VERSION_CODE,
    configuredRepo: String = "",
    onCheckNow: () -> Unit,
    onDownload: (String) -> Unit,
    onOpenReleasePage: (String) -> Unit,
    onSaveCustomRepo: (String) -> Boolean,
    onDismiss: () -> Unit
) {
    val ext = LocalRenokoColors.current
    var repoInput by remember(configuredRepo) { mutableStateOf(configuredRepo) }
    var repoError by remember { mutableStateOf<String?>(null) }
    val canEditRepo = BuildConfig.UPDATE_REPO.isBlank()

    RenokoBottomSheet(
        title = "App updates",
        onDismiss = onDismiss
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
        Text(
            text = "Installed version: v$installedVersion (build $installedBuild)",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )

        when (state) {
            is AppUpdateUiState.Checking -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp
                    )
                    Text(
                        text = "Checking GitHub Releases for a newer APK…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            is AppUpdateUiState.UpdateAvailable -> {
                val release = state.release
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${release.title} is ready",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (release.releaseNotes.isNotBlank()) {
                            Text(
                                text = release.releaseNotes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.9f)
                            )
                        }
                        Text(
                            text = "After the APK downloads, tap it in your notifications or Downloads folder to update Renoko in place without losing your data.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }

                RenokoButton(
                    label = "Download APK (v${release.versionName})",
                    icon = RenokoIcons.Download,
                    block = true,
                    onClick = { onDownload(release.preferredDownloadUrl) },
                    modifier = Modifier.testTag("profile_update_download_button")
                )
                RenokoButton(
                    label = "View release on GitHub",
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = { onOpenReleasePage(release.releasePageUrl) },
                    modifier = Modifier.testTag("profile_update_github_button")
                )
            }

            is AppUpdateUiState.UpToDate -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.successContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = RenokoIcons.CheckCircle,
                            contentDescription = null,
                            tint = ext.success,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "You're on the latest published version of Renoko.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.success
                        )
                    }
                }
                RenokoButton(
                    label = "Check again",
                    icon = RenokoIcons.Refresh,
                    variant = RenokoButtonStyle.OUTLINED,
                    block = true,
                    onClick = onCheckNow,
                    modifier = Modifier.testTag("profile_check_updates_button")
                )
            }

            is AppUpdateUiState.Error -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ext.warningContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.warning,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                RenokoButton(
                    label = "Try again",
                    icon = RenokoIcons.Refresh,
                    block = true,
                    onClick = onCheckNow,
                    modifier = Modifier.testTag("profile_check_updates_button")
                )
            }

            is AppUpdateUiState.Idle -> {
                RenokoButton(
                    label = "Check for updates",
                    icon = RenokoIcons.Refresh,
                    block = true,
                    onClick = onCheckNow,
                    modifier = Modifier.testTag("profile_check_updates_button")
                )
            }

            is AppUpdateUiState.NotConfigured -> {
                Text(
                    text = "APKs built by GitHub Actions check your repository automatically. For a locally exported APK, enter your public GitHub repository below to enable update checks.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (canEditRepo) {
            RenokoTextField(
                value = repoInput,
                onValueChange = {
                    repoInput = it
                    repoError = null
                },
                label = "Public GitHub repository",
                placeholder = "owner/renoko",
                modifier = Modifier.testTag("profile_update_repo_input")
            )
            if (repoError != null) {
                Text(
                    text = repoError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.critical
                )
            }
            RenokoButton(
                label = if (configuredRepo.isBlank()) "Save and check" else "Update repository",
                variant = if (state is AppUpdateUiState.NotConfigured) {
                    RenokoButtonStyle.PRIMARY
                } else {
                    RenokoButtonStyle.OUTLINED
                },
                block = true,
                onClick = {
                    val saved = onSaveCustomRepo(repoInput)
                    if (!saved) {
                        repoError = "Enter a repository like username/renoko."
                    }
                },
                modifier = Modifier.testTag("profile_save_update_repo_button")
            )
        } else if (configuredRepo.isNotBlank()) {
            Text(
                text = "Release source: github.com/$configuredRepo",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
