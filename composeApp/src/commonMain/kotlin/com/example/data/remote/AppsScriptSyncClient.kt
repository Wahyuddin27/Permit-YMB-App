package com.example.data.remote

import com.example.platform.createPlatformHttpClient
import com.example.platform.currentTimeMillis
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

class AppsScriptHttpException(
    val statusCode: Int,
    override val message: String,
) : Exception(message)

class PermanentSyncException(message: String) : IllegalStateException(message)

@Serializable
data class SheetFilePayload(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val base64Data: String,
)

@Serializable
data class SheetSubmissionPayload(
    val localId: Long,
    val submittedAt: String,
    val departemen: String,
    val namaPenandatangan: String,
    val jenisIzinKerja: String,
    val tingkatPekerjaan: String,
    val lokasiPekerjaan: String,
    val uraianPekerjaan: String,
    val waktuMulaiBekerja: String,
    val waktuBerakhirBekerja: String,
    val keterangan: String,
    val uploadFilesToOwnerDrive: Boolean,
    val dokumentasiIzinKerja: List<SheetFilePayload>,
    val fotoLokasiIzinKerja: SheetFilePayload?,
)

@Serializable
data class AppsScriptResponse(
    val status: String? = null,
    val message: String? = null,
    val sheetName: String? = null,
    val timestamp: String? = null,
)

@Serializable
data class ChartCategoryCount(
    val label: String = "",
    val count: Int = 0,
)

@Serializable
data class SheetStatsResponse(
    val status: String? = null,
    val sheetName: String? = null,
    val totalResponses: Int? = null,
    val departemenCounts: List<ChartCategoryCount>? = null,
    val namaPenandatanganCounts: List<ChartCategoryCount>? = null,
    val jenisIzinCounts: List<ChartCategoryCount>? = null,
    val tingkatPekerjaanCounts: List<ChartCategoryCount>? = null,
    val lokasiPekerjaanCounts: List<ChartCategoryCount>? = null,
    val updatedAt: String? = null,
    val message: String? = null,
)

open class AppsScriptSyncClient {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val client by lazy { createPlatformHttpClient() }

    open suspend fun submitToSheet(
        webAppUrl: String,
        payload: SheetSubmissionPayload,
    ): Result<AppsScriptResponse> = withContext(Dispatchers.IO) {
        runCatching {
            validateWebAppUrl(webAppUrl)
            val bodyJson = json.encodeToString(SheetSubmissionPayload.serializer(), payload)
            val response = client.post(webAppUrl.trim()) {
                contentType(ContentType.Application.Json)
                setBody(bodyJson)
            }
            val rawBody = response.bodyAsText().trim()
            if (!response.status.isSuccess()) {
                throw AppsScriptHttpException(
                    statusCode = response.status.value,
                    message = "HTTP ${response.status.value}: ${response.status.description}",
                )
            }
            if (rawBody.startsWith("<") || rawBody.contains("accounts.google.com")) {
                throw PermanentSyncException(
                    "Apps Script meminta login Google. Pastikan deployment Web App disetel ke 'Who has access: Anyone (Siapa saja)'."
                )
            }
            val parsed = runCatching {
                json.decodeFromString(AppsScriptResponse.serializer(), rawBody)
            }.getOrNull()
            if (parsed?.status.equals("error", ignoreCase = true)) {
                throw PermanentSyncException(parsed?.message ?: "Apps Script mengembalikan error.")
            }
            parsed ?: AppsScriptResponse(
                status = "success",
                message = "Data berhasil dikirim ke Google Sheet",
                timestamp = payload.submittedAt,
            )
        }
    }

    open suspend fun fetchSheetStats(webAppUrl: String): Result<SheetStatsResponse> = withContext(Dispatchers.IO) {
        runCatching {
            validateWebAppUrl(webAppUrl)
            val baseUrl = webAppUrl.trim()
            val cacheBuster = currentTimeMillis()
            val statsUrl = if (baseUrl.contains("?")) {
                "$baseUrl&action=stats&t=$cacheBuster"
            } else {
                "$baseUrl?action=stats&t=$cacheBuster"
            }
            val response = client.get(statsUrl)
            val rawBody = response.bodyAsText().trim()
            if (!response.status.isSuccess()) {
                throw AppsScriptHttpException(
                    statusCode = response.status.value,
                    message = "HTTP ${response.status.value}: ${response.status.description}",
                )
            }
            if (rawBody.startsWith("<") || rawBody.contains("accounts.google.com")) {
                throw PermanentSyncException(
                    "Apps Script meminta login Google. Pastikan akses Web App disetel ke 'Siapa saja (Anyone)'."
                )
            }
            val parsed = runCatching {
                json.decodeFromString(SheetStatsResponse.serializer(), rawBody)
            }.getOrNull() ?: throw PermanentSyncException("Respons Google Sheet tidak valid.")
            if (parsed.status.equals("error", ignoreCase = true)) {
                throw PermanentSyncException(parsed.message ?: "Apps Script mengembalikan error.")
            }
            parsed
        }
    }

    open suspend fun testConnection(webAppUrl: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            validateWebAppUrl(webAppUrl)
            val response = client.get(webAppUrl.trim())
            val rawBody = response.bodyAsText().trim()
            if (!response.status.isSuccess()) {
                throw AppsScriptHttpException(
                    statusCode = response.status.value,
                    message = "HTTP ${response.status.value}: ${response.status.description}",
                )
            }
            if (rawBody.startsWith("<") || rawBody.contains("accounts.google.com")) {
                throw PermanentSyncException(
                    "URL mengarah ke halaman login Google. Ubah akses deployment Web App menjadi 'Siapa saja (Anyone)'."
                )
            }
            val parsed = runCatching {
                json.decodeFromString(AppsScriptResponse.serializer(), rawBody)
            }.getOrNull()
            if (parsed?.status.equals("ok", ignoreCase = true) ||
                parsed?.status.equals("success", ignoreCase = true)
            ) {
                parsed?.message ?: "Terhubung ke Google Sheet (${parsed?.sheetName ?: "Siap"})"
            } else {
                "Koneksi HTTP ${response.status.value} berhasil."
            }
        }
    }

    private fun validateWebAppUrl(url: String) {
        val trimmed = url.trim()
        if (trimmed.isBlank()) {
            throw PermanentSyncException("URL Web App Google Apps Script belum diisi.")
        }
        if (!trimmed.startsWith("https://")) {
            throw PermanentSyncException("URL harus diawali dengan https://")
        }
    }
}
