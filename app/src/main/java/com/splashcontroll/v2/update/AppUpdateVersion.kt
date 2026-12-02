package com.splashcontroll.v2.update

import java.net.URI
import java.util.Locale

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkUrl: String,
    val apkSizeBytes: Long,
    val apkName: String
)

data class GithubReleaseAsset(
    val name: String,
    val downloadUrl: String,
    val sizeBytes: Long
)

private val REPO_REGEX = Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
private val ALLOWED_APK_HOSTS = setOf(
    "github.com",
    "objects.githubusercontent.com",
    "release-assets.githubusercontent.com",
    "github-releases.githubusercontent.com"
)

fun isValidGithubRepo(repo: String): Boolean = REPO_REGEX.matches(repo.trim())

fun normalizeVersionName(raw: String): String {
    val trimmed = raw.trim()
    return if (trimmed.startsWith("v", ignoreCase = true) && trimmed.length > 1 && trimmed[1].isDigit()) {
        trimmed.substring(1)
    } else {
        trimmed
    }
}

/**
 * Compares two version strings (e.g. "1.2.0" vs "1.10.0", "1.1" vs "1.0").
 * Returns true if [remoteVersion] is strictly newer than [currentVersion].
 */
fun isNewerVersion(remoteVersion: String, currentVersion: String): Boolean {
    val remoteParts = parseVersionParts(remoteVersion)
    val currentParts = parseVersionParts(currentVersion)
    if (remoteParts.isEmpty() || currentParts.isEmpty()) return false

    val maxLen = maxOf(remoteParts.size, currentParts.size)
    for (i in 0 until maxLen) {
        val r = remoteParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (r != c) return r > c
    }
    return false
}

private fun parseVersionParts(raw: String): List<Int> {
    val clean = normalizeVersionName(raw)
        .substringBefore('-')
        .substringBefore('+')
        .trim()
    if (clean.isEmpty()) return emptyList()
    return clean.split('.').mapNotNull { segment ->
        segment.takeWhile { it.isDigit() }.toIntOrNull()
    }
}

fun isAllowedApkDownloadUrl(url: String): Boolean {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return false
    if (!uri.scheme.equals("https", ignoreCase = true)) return false
    val host = uri.host?.lowercase(Locale.US) ?: return false
    return host in ALLOWED_APK_HOSTS || host.endsWith(".githubusercontent.com")
}

fun selectBestApkAsset(assets: List<GithubReleaseAsset>): GithubReleaseAsset? {
    val validApks = assets.filter {
        it.name.endsWith(".apk", ignoreCase = true) && isAllowedApkDownloadUrl(it.downloadUrl)
    }
    if (validApks.isEmpty()) return null
    return validApks.firstOrNull { it.name.contains("release", ignoreCase = true) }
        ?: validApks.firstOrNull { !it.name.contains("debug", ignoreCase = true) }
        ?: validApks.first()
}

fun formatApkSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = bytes / 1024.0
        String.format(Locale.US, "%.0f KB", kb)
    }
}

