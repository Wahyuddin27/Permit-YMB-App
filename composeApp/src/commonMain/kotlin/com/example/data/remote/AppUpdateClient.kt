package com.example.data.remote

import com.example.data.model.RemoteAppVersion
import com.example.platform.PlatformAppUpdater
import com.example.platform.createPlatformHttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

object VersionManifestTemplate {
    const val SAMPLE_JSON = """{
  "versionCode": 2,
  "versionName": "1.1.0",
  "apkUrl": "https://github.com/OWNER/REPO/releases/download/v1.1.0/permit-ymb-v1.1.0.apk",
  "sha256": "",
  "releaseNotes": "Pembaruan fitur dan perbaikan sinkronisasi.",
  "mandatory": false
}"""
}

open class AppUpdateClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val client by lazy { createPlatformHttpClient() }

    open suspend fun fetchVersionManifest(manifestUrl: String): Result<RemoteAppVersion> =
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = validateHttpsUrl(
                    url = manifestUrl,
                    emptyError = "URL file version.json (GitHub Releases / Firebase) belum diisi.",
                )
                val response = client.get(trimmed) {
                    header(HttpHeaders.CacheControl, "no-cache")
                    header(HttpHeaders.Pragma, "no-cache")
                }
                if (!response.status.isSuccess()) {
                    throw AppsScriptHttpException(
                        statusCode = response.status.value,
                        message = "Gagal mengambil version.json (HTTP ${response.status.value}).",
                    )
                }
                val rawBody = response.bodyAsText().trim()
                val parsed = runCatching {
                    json.decodeFromString(RemoteAppVersion.serializer(), rawBody)
                }.getOrNull() ?: throw PermanentSyncException(
                    "Format file version.json tidak valid."
                )

                if (parsed.versionCode <= 0 || parsed.versionName.isBlank()) {
                    throw PermanentSyncException(
                        "Field versionCode / versionName pada version.json belum lengkap."
                    )
                }
                validateHttpsUrl(
                    url = parsed.resolvedApkUrl,
                    emptyError = "URL unduhan APK (apkUrl) pada version.json kosong.",
                )
                parsed
            }
        }

    open suspend fun downloadApk(
        apkUrl: String,
        targetApkPath: String,
        expectedSha256: String?,
        platformAppUpdater: PlatformAppUpdater,
        onProgress: (downloadedBytes: Long, totalBytes: Long?) -> Unit,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedUrl = validateHttpsUrl(
                url = apkUrl,
                emptyError = "URL file APK tidak boleh kosong.",
            )
            val tempPath = "$targetApkPath.tmp"
            platformAppUpdater.deleteFile(tempPath)

            val sink = platformAppUpdater.openFileSink(tempPath)
            var downloaded = 0L
            try {
                client.prepareGet(trimmedUrl) {
                    timeout {
                        requestTimeoutMillis = 300_000L
                        socketTimeoutMillis = 60_000L
                    }
                    header(HttpHeaders.CacheControl, "no-cache")
                }.execute { response ->
                    if (!response.status.isSuccess()) {
                        throw AppsScriptHttpException(
                            statusCode = response.status.value,
                            message = "Gagal mengunduh APK (HTTP ${response.status.value}).",
                        )
                    }
                    val totalBytes = response.contentLength()
                    val channel = response.bodyAsChannel()
                    val buffer = ByteArray(16 * 1024)
                    while (!channel.isClosedForRead) {
                        val bytesRead = channel.readAvailable(buffer, 0, buffer.size)
                        if (bytesRead < 0) break
                        if (bytesRead > 0) {
                            sink.write(buffer, bytesRead)
                            downloaded += bytesRead
                            onProgress(downloaded, totalBytes)
                        }
                    }
                }
                sink.close()
            } catch (err: Throwable) {
                sink.abort()
                throw err
            }

            if (downloaded <= 0L) {
                platformAppUpdater.deleteFile(tempPath)
                throw PermanentSyncException("File APK yang diunduh kosong (0 byte).")
            }

            val cleanExpectedHash = expectedSha256?.trim()?.lowercase()?.takeIf { it.isNotBlank() }
            if (cleanExpectedHash != null) {
                val actualHash = platformAppUpdater.computeFileSha256(tempPath)?.lowercase()
                if (actualHash != cleanExpectedHash) {
                    platformAppUpdater.deleteFile(tempPath)
                    throw PermanentSyncException(
                        "Verifikasi SHA-256 gagal. File APK pembaruan tidak cocok atau rusak."
                    )
                }
            }

            if (!platformAppUpdater.renameFile(tempPath, targetApkPath)) {
                platformAppUpdater.deleteFile(tempPath)
                throw PermanentSyncException("Gagal menyimpan file APK pembaruan.")
            }

            targetApkPath
        }
    }

    private fun validateHttpsUrl(url: String, emptyError: String): String {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw PermanentSyncException(emptyError)
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            throw PermanentSyncException("URL harus menggunakan HTTPS yang aman.")
        }
        return trimmed
    }
}
