package com.example.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

actual class PlatformAppUpdater actual constructor(
    context: PlatformContext,
) {
    private val androidContext = context.androidContext

    actual val supportsInAppApkInstall: Boolean = true

    actual fun getInstalledVersion(): InstalledAppVersion {
        return runCatching {
            val packageInfo = androidContext.packageManager.getPackageInfo(androidContext.packageName, 0)
            InstalledAppVersion(
                versionCode = PackageInfoCompat.getLongVersionCode(packageInfo).toInt(),
                versionName = packageInfo.versionName ?: "1.1",
            )
        }.getOrDefault(InstalledAppVersion(versionCode = 2, versionName = "1.1"))
    }

    actual fun getUpdateApkFilePath(fileName: String): String {
        val updatesDir = File(androidContext.cacheDir, "updates").apply {
            if (!exists()) mkdirs()
        }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "update.apk" }
        return File(updatesDir, safeName).absolutePath
    }

    actual fun canRequestPackageInstalls(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            androidContext.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    actual fun openInstallPermissionSettings(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${androidContext.packageName}"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            androidContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    actual fun triggerApkSystemInstaller(apkFilePath: String): ApkInstallLaunchResult {
        val apkFile = File(apkFilePath)
        if (!apkFile.exists() || apkFile.length() == 0L) {
            return ApkInstallLaunchResult.Error("File APK pembaruan tidak ditemukan atau kosong.")
        }

        if (!canRequestPackageInstalls()) {
            return ApkInstallLaunchResult.RequiresUnknownSourcesPermission
        }

        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                androidContext,
                "${androidContext.packageName}.fileprovider",
                apkFile,
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            androidContext.startActivity(installIntent)
            ApkInstallLaunchResult.LaunchedSystemInstaller
        }.getOrElse { error ->
            ApkInstallLaunchResult.Error(
                error.message ?: "Gagal membuka installer sistem Android untuk file APK."
            )
        }
    }

    actual fun computeFileSha256(filePath: String): String? {
        val file = File(filePath)
        if (!file.exists()) return null
        return runCatching {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString(separator = "") { byte ->
                "%02x".format(byte)
            }
        }.getOrNull()
    }

    actual fun fileExists(filePath: String): Boolean = File(filePath).exists()

    actual fun deleteFile(filePath: String) {
        runCatching {
            val file = File(filePath)
            if (file.exists()) file.delete()
        }
    }

    actual fun openFileSink(filePath: String): UpdateFileSink {
        val target = File(filePath)
        target.parentFile?.let { parent ->
            if (!parent.exists()) parent.mkdirs()
        }
        val stream = BufferedOutputStream(FileOutputStream(target, false), 16 * 1024)
        return object : UpdateFileSink {
            override fun write(bytes: ByteArray, length: Int) {
                if (length > 0) {
                    stream.write(bytes, 0, length)
                }
            }

            override fun close() {
                stream.flush()
                stream.close()
            }

            override fun abort() {
                runCatching { stream.close() }
                runCatching { if (target.exists()) target.delete() }
            }
        }
    }

    actual fun renameFile(sourcePath: String, targetPath: String): Boolean {
        val src = File(sourcePath)
        val dst = File(targetPath)
        if (!src.exists()) return false
        if (dst.exists()) dst.delete()
        return src.renameTo(dst)
    }

    actual fun openExternalUrl(url: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            androidContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
