package com.example.platform

import com.example.data.local.iosDocumentDirectoryPath
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSFileManager
import platform.Foundation.NSOutputStream
import platform.Foundation.NSURL
import platform.Foundation.outputStreamToFileAtPath
import platform.UIKit.UIApplication

@OptIn(ExperimentalForeignApi::class)
actual class PlatformAppUpdater actual constructor(
    context: PlatformContext,
) {
    private val fileManager = NSFileManager.defaultManager

    actual val supportsInAppApkInstall: Boolean = false

    actual fun getInstalledVersion(): InstalledAppVersion {
        val info = NSBundle.mainBundle.infoDictionary
        val code = info?.get("CFBundleVersion")?.toString()?.toIntOrNull() ?: 1
        val name = info?.get("CFBundleShortVersionString")?.toString()?.takeIf { it.isNotBlank() } ?: "1.0"
        return InstalledAppVersion(versionCode = code, versionName = name)
    }

    actual fun getUpdateApkFilePath(fileName: String): String {
        val updatesDir = "${iosDocumentDirectoryPath()}/updates"
        if (!fileManager.fileExistsAtPath(updatesDir)) {
            fileManager.createDirectoryAtPath(
                path = updatesDir,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
            )
        }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "update.apk" }
        return "$updatesDir/$safeName"
    }

    actual fun canRequestPackageInstalls(): Boolean = false

    actual fun openInstallPermissionSettings(): Boolean = false

    actual fun triggerApkSystemInstaller(apkFilePath: String): ApkInstallLaunchResult {
        return ApkInstallLaunchResult.Error("Instalasi APK langsung hanya tersedia di perangkat Android.")
    }

    actual fun computeFileSha256(filePath: String): String? = null

    actual fun fileExists(filePath: String): Boolean = fileManager.fileExistsAtPath(filePath)

    actual fun deleteFile(filePath: String) {
        if (fileManager.fileExistsAtPath(filePath)) {
            fileManager.removeItemAtPath(filePath, error = null)
        }
    }

    actual fun openFileSink(filePath: String): UpdateFileSink {
        val stream = NSOutputStream.outputStreamToFileAtPath(filePath, append = false)
        stream.open()
        return object : UpdateFileSink {
            override fun write(bytes: ByteArray, length: Int) {
                if (length <= 0) return
                bytes.usePinned { pinned ->
                    stream.write(pinned.addressOf(0).reinterpret(), maxLength = length.convert())
                }
            }

            override fun close() {
                stream.close()
            }

            override fun abort() {
                stream.close()
                deleteFile(filePath)
            }
        }
    }

    actual fun renameFile(sourcePath: String, targetPath: String): Boolean {
        deleteFile(targetPath)
        return fileManager.moveItemAtPath(sourcePath, toPath = targetPath, error = null)
    }

    actual fun openExternalUrl(url: String): Boolean {
        val nsUrl = NSURL.URLWithString(url) ?: return false
        UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any?>(), null)
        return true
    }
}
