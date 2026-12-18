package com.example.data.repository

import com.example.data.local.SheetConfigStore
import com.example.data.model.AppUpdateUiState
import com.example.data.model.AppVersionComparator
import com.example.data.model.RemoteAppVersion
import com.example.data.remote.AppUpdateClient
import com.example.data.remote.NetworkMonitor
import com.example.platform.ApkInstallLaunchResult
import com.example.platform.InstalledAppVersion
import com.example.platform.PlatformAppUpdater
import kotlinx.coroutines.flow.Flow

class AppUpdateRepository(
    private val configStore: SheetConfigStore,
    private val updateClient: AppUpdateClient,
    private val networkMonitor: NetworkMonitor,
    private val platformUpdater: PlatformAppUpdater,
) {
    val installedVersion: InstalledAppVersion = platformUpdater.getInstalledVersion()
    val supportsInAppApkInstall: Boolean = platformUpdater.supportsInAppApkInstall
    val manifestUrlFlow: Flow<String> = configStore.versionManifestUrlFlow

    suspend fun getManifestUrl(): String = configStore.getVersionManifestUrl()

    suspend fun saveManifestUrl(url: String) {
        configStore.saveVersionManifestUrl(url)
    }

    suspend fun checkForUpdate(
        overrideUrl: String? = null,
        silent: Boolean = false,
    ): AppUpdateUiState {
        val url = (overrideUrl ?: configStore.getVersionManifestUrl()).trim()
        if (url.isBlank()) {
            return AppUpdateUiState.Idle(
                installed = installedVersion,
                hasManifestUrl = false,
            )
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            return if (silent) {
                AppUpdateUiState.Idle(installed = installedVersion, hasManifestUrl = true)
            } else {
                AppUpdateUiState.Error(
                    installed = installedVersion,
                    message = "Perangkat sedang offline. Aktifkan internet untuk mengecek pembaruan.",
                )
            }
        }

        val result = updateClient.fetchVersionManifest(url)
        return result.fold(
            onSuccess = { remote ->
                if (AppVersionComparator.isUpdateAvailable(installedVersion, remote)) {
                    AppUpdateUiState.UpdateAvailable(
                        installed = installedVersion,
                        remote = remote,
                    )
                } else {
                    AppUpdateUiState.UpToDate(
                        installed = installedVersion,
                        latestChecked = remote,
                    )
                }
            },
            onFailure = { err ->
                if (silent) {
                    AppUpdateUiState.Idle(installed = installedVersion, hasManifestUrl = true)
                } else {
                    AppUpdateUiState.Error(
                        installed = installedVersion,
                        message = err.message ?: "Gagal memeriksa pembaruan dari server.",
                    )
                }
            },
        )
    }

    suspend fun downloadAndTriggerInstall(
        remote: RemoteAppVersion,
        onStateChange: (AppUpdateUiState) -> Unit,
    ) {
        if (!networkMonitor.isCurrentlyOnline()) {
            onStateChange(
                AppUpdateUiState.Error(
                    installed = installedVersion,
                    message = "Koneksi internet tidak tersedia untuk mengunduh APK.",
                    retryRemote = remote,
                )
            )
            return
        }

        if (!supportsInAppApkInstall) {
            val targetUrl = remote.releasePageUrl?.takeIf { it.isNotBlank() } ?: remote.resolvedApkUrl
            platformUpdater.openExternalUrl(targetUrl)
            onStateChange(AppUpdateUiState.UpdateAvailable(installedVersion, remote))
            return
        }

        onStateChange(
            AppUpdateUiState.Downloading(
                installed = installedVersion,
                remote = remote,
                downloadedBytes = 0L,
                totalBytes = null,
            )
        )

        val targetPath = platformUpdater.getUpdateApkFilePath(
            fileName = "permit-ymb-v${remote.versionName}-b${remote.versionCode}.apk",
        )

        val downloadResult = updateClient.downloadApk(
            apkUrl = remote.resolvedApkUrl,
            targetApkPath = targetPath,
            expectedSha256 = remote.sha256,
            platformAppUpdater = platformUpdater,
            onProgress = { downloaded, total ->
                onStateChange(
                    AppUpdateUiState.Downloading(
                        installed = installedVersion,
                        remote = remote,
                        downloadedBytes = downloaded,
                        totalBytes = total,
                    )
                )
            },
        )

        downloadResult.fold(
            onSuccess = { apkPath ->
                triggerInstall(remote, apkPath, onStateChange)
            },
            onFailure = { err ->
                onStateChange(
                    AppUpdateUiState.Error(
                        installed = installedVersion,
                        message = err.message ?: "Gagal mengunduh file APK pembaruan.",
                        retryRemote = remote,
                    )
                )
            },
        )
    }

    fun triggerInstall(
        remote: RemoteAppVersion,
        apkFilePath: String,
        onStateChange: (AppUpdateUiState) -> Unit,
    ) {
        when (val result = platformUpdater.triggerApkSystemInstaller(apkFilePath)) {
            ApkInstallLaunchResult.LaunchedSystemInstaller -> {
                onStateChange(
                    AppUpdateUiState.ReadyToInstall(
                        installed = installedVersion,
                        remote = remote,
                        apkFilePath = apkFilePath,
                        needsUnknownSourcesPermission = false,
                        installerLaunchedOnce = true,
                    )
                )
            }

            ApkInstallLaunchResult.RequiresUnknownSourcesPermission -> {
                onStateChange(
                    AppUpdateUiState.ReadyToInstall(
                        installed = installedVersion,
                        remote = remote,
                        apkFilePath = apkFilePath,
                        needsUnknownSourcesPermission = true,
                        installerLaunchedOnce = false,
                    )
                )
            }

            is ApkInstallLaunchResult.Error -> {
                onStateChange(
                    AppUpdateUiState.Error(
                        installed = installedVersion,
                        message = result.message,
                        retryRemote = remote,
                    )
                )
            }
        }
    }

    fun openInstallPermissionSettings(): Boolean = platformUpdater.openInstallPermissionSettings()

    fun canRequestPackageInstalls(): Boolean = platformUpdater.canRequestPackageInstalls()

    fun openExternalRelease(remote: RemoteAppVersion): Boolean {
        val target = remote.releasePageUrl?.takeIf { it.isNotBlank() } ?: remote.resolvedApkUrl
        if (target.isBlank()) return false
        return platformUpdater.openExternalUrl(target)
    }
}
