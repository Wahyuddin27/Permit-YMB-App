package com.example.platform

data class InstalledAppVersion(
    val versionCode: Int,
    val versionName: String,
)

sealed interface ApkInstallLaunchResult {
    data object LaunchedSystemInstaller : ApkInstallLaunchResult
    data object RequiresUnknownSourcesPermission : ApkInstallLaunchResult
    data class Error(val message: String) : ApkInstallLaunchResult
}

interface UpdateFileSink {
    fun write(bytes: ByteArray, length: Int)
    fun close()
    fun abort()
}

expect class PlatformAppUpdater(context: PlatformContext) {
    val supportsInAppApkInstall: Boolean
    fun getInstalledVersion(): InstalledAppVersion
    fun getUpdateApkFilePath(fileName: String): String
    fun canRequestPackageInstalls(): Boolean
    fun openInstallPermissionSettings(): Boolean
    fun triggerApkSystemInstaller(apkFilePath: String): ApkInstallLaunchResult
    fun computeFileSha256(filePath: String): String?
    fun fileExists(filePath: String): Boolean
    fun deleteFile(filePath: String)
    fun openFileSink(filePath: String): UpdateFileSink
    fun renameFile(sourcePath: String, targetPath: String): Boolean
    fun openExternalUrl(url: String): Boolean
}
