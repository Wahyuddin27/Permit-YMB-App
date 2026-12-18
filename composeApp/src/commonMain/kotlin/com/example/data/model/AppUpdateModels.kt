package com.example.data.model

import com.example.platform.InstalledAppVersion
import kotlinx.serialization.Serializable

@Serializable
data class RemoteAppVersion(
    val versionCode: Int = 0,
    val versionName: String = "",
    val apkUrl: String = "",
    val downloadUrl: String? = null,
    val sha256: String? = null,
    val releaseNotes: String = "",
    val changelog: String? = null,
    val mandatory: Boolean = false,
    val publishedAt: String? = null,
    val releasePageUrl: String? = null,
) {
    val resolvedApkUrl: String
        get() = apkUrl.ifBlank { downloadUrl.orEmpty() }.trim()

    val resolvedReleaseNotes: String
        get() = releaseNotes.ifBlank { changelog.orEmpty() }.trim()
}

object AppVersionComparator {
    fun isUpdateAvailable(
        installed: InstalledAppVersion,
        remote: RemoteAppVersion,
    ): Boolean {
        if (remote.versionCode <= 0) return false
        if (remote.versionCode > installed.versionCode) return true
        if (remote.versionCode < installed.versionCode) return false
        return compareSemVer(remote.versionName, installed.versionName) > 0
    }

    fun compareSemVer(remoteName: String, installedName: String): Int {
        val remoteParts = parseNumericParts(remoteName)
        val installedParts = parseNumericParts(installedName)
        val maxLen = maxOf(remoteParts.size, installedParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = installedParts.getOrElse(i) { 0 }
            if (r != l) return r.compareTo(l)
        }
        return 0
    }

    private fun parseNumericParts(versionName: String): List<Int> {
        val cleaned = versionName.trim().removePrefix("v").removePrefix("V")
        val core = cleaned.substringBefore('-').substringBefore('+')
        return core.split('.')
            .mapNotNull { segment ->
                segment.takeWhile { it.isDigit() }.toIntOrNull()
            }
    }
}

sealed interface AppUpdateUiState {
    data class Idle(
        val installed: InstalledAppVersion,
        val hasManifestUrl: Boolean,
    ) : AppUpdateUiState

    data class Checking(
        val installed: InstalledAppVersion,
    ) : AppUpdateUiState

    data class UpToDate(
        val installed: InstalledAppVersion,
        val latestChecked: RemoteAppVersion,
    ) : AppUpdateUiState

    data class UpdateAvailable(
        val installed: InstalledAppVersion,
        val remote: RemoteAppVersion,
    ) : AppUpdateUiState

    data class Downloading(
        val installed: InstalledAppVersion,
        val remote: RemoteAppVersion,
        val downloadedBytes: Long,
        val totalBytes: Long?,
    ) : AppUpdateUiState {
        val progressFraction: Float?
            get() = totalBytes?.takeIf { it > 0L }?.let { total ->
                (downloadedBytes.toFloat() / total.toFloat()).coerceIn(0f, 1f)
            }
    }

    data class ReadyToInstall(
        val installed: InstalledAppVersion,
        val remote: RemoteAppVersion,
        val apkFilePath: String,
        val needsUnknownSourcesPermission: Boolean = false,
        val installerLaunchedOnce: Boolean = false,
    ) : AppUpdateUiState

    data class Error(
        val installed: InstalledAppVersion,
        val message: String,
        val retryRemote: RemoteAppVersion? = null,
    ) : AppUpdateUiState
}
