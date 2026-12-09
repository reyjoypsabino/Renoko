package com.renoko.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.renoko.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val releasePageUrl: String,
    val publishedAt: String? = null
) {
    val preferredDownloadUrl: String
        get() = apkDownloadUrl?.takeIf { it.isNotBlank() } ?: releasePageUrl
}

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(
        val installedVersion: String,
        val checkedAtMs: Long
    ) : AppUpdateUiState

    data class UpdateAvailable(
        val installedVersion: String,
        val release: AppReleaseInfo,
        val isDismissedForBanner: Boolean = false
    ) : AppUpdateUiState

    data object NotConfigured : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

@Serializable
private data class GitHubReleaseAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String? = null,
    val body: String? = null,
    @SerialName("html_url") val htmlUrl: String = "",
    @SerialName("published_at") val publishedAt: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubReleaseAssetDto> = emptyList()
)

object AppUpdateChecker {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val repoSlugRegex = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")

    fun normalizeRepoSlug(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var cleaned = raw.trim()
        cleaned = cleaned.removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removePrefix("/")
            .removeSuffix("/")
            .removeSuffix(".git")
        val segments = cleaned.split("/").filter { it.isNotBlank() }
        if (segments.size < 2) return null
        val slug = "${segments[0]}/${segments[1]}"
        return slug.takeIf { repoSlugRegex.matches(it) }
    }

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").trim()

    fun compareVersions(candidate: String, current: String): Int {
        val candidateParts = parseNumericParts(candidate)
        val currentParts = parseNumericParts(current)
        if (candidateParts.isEmpty() && currentParts.isEmpty()) {
            return normalizeVersion(candidate).compareTo(normalizeVersion(current))
        }
        val maxLen = maxOf(candidateParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val a = candidateParts.getOrElse(i) { 0 }
            val b = currentParts.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        return 0
    }

    fun isNewerVersion(latestTagOrVersion: String, installedVersion: String): Boolean {
        val cleanLatest = normalizeVersion(latestTagOrVersion)
        val cleanInstalled = normalizeVersion(installedVersion)
        if (cleanLatest.isBlank()) return false
        return compareVersions(cleanLatest, cleanInstalled) > 0
    }

    fun parseGitHubReleaseJson(jsonText: String): AppReleaseInfo? {
        val dto = runCatching { json.decodeFromString<GitHubReleaseDto>(jsonText) }.getOrNull()
            ?: return null
        if (dto.draft || dto.tagName.isBlank()) return null

        val safeReleaseUrl = dto.htmlUrl.trim().takeIf { it.startsWith("https://") }
            ?: return null
        val apkUrl = dto.assets
            .firstOrNull { it.name.endsWith(".apk", ignoreCase = true) && it.browserDownloadUrl.startsWith("https://") }
            ?.browserDownloadUrl
            ?.trim()

        val cleanVersion = normalizeVersion(dto.tagName)
        val cleanTitle = dto.name?.trim()?.takeIf { it.isNotBlank() } ?: "Renoko v$cleanVersion"
        val cleanNotes = dto.body
            ?.trim()
            ?.replace("\r\n", "\n")
            ?.take(600)
            .orEmpty()

        return AppReleaseInfo(
            tagName = dto.tagName.trim(),
            versionName = cleanVersion,
            title = cleanTitle,
            releaseNotes = cleanNotes,
            apkDownloadUrl = apkUrl,
            releasePageUrl = safeReleaseUrl,
            publishedAt = dto.publishedAt
        )
    }

    suspend fun fetchLatestRelease(repoSlug: String): Result<AppReleaseInfo?> = withContext(Dispatchers.IO) {
        val cleanSlug = normalizeRepoSlug(repoSlug)
            ?: return@withContext Result.failure(IllegalArgumentException("Enter a valid GitHub repository like owner/renoko."))

        var connection: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/$cleanSlug/releases/latest")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Renoko-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            when (code) {
                HttpURLConnection.HTTP_OK -> {
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    Result.success(parseGitHubReleaseJson(body))
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    // Repo has no published GitHub Release yet (or repo is private/misspelled).
                    Result.success(null)
                }
                403 -> {
                    Result.failure(IllegalStateException("GitHub rate limit reached. Try again in a few minutes."))
                }
                else -> {
                    Result.failure(IllegalStateException("Could not check GitHub Releases (HTTP $code)."))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    fun openUpdateUrl(context: Context, url: String) {
        val clean = url.trim()
        if (!clean.startsWith("https://")) return
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(clean))
        runCatching { context.startActivity(intent) }
    }

    private fun parseNumericParts(version: String): List<Int> {
        val clean = normalizeVersion(version)
            .substringBefore('-')
            .substringBefore('+')
        return clean.split(".")
            .mapNotNull { part -> part.filter { it.isDigit() }.toIntOrNull() }
    }
}
