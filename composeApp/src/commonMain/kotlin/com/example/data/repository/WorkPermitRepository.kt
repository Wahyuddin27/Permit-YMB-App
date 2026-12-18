package com.example.data.repository

import com.example.data.local.CapturedPhotoFile
import com.example.data.local.LocalAttachmentStorage
import com.example.data.local.PickedMediaFile
import com.example.data.local.SheetConfigStore
import com.example.data.local.WorkPermitDao
import com.example.data.model.AppThemeMode
import com.example.data.model.DashboardSummary
import com.example.data.model.LocalAttachment
import com.example.data.model.SheetSyncConfig
import com.example.data.model.SyncStatus
import com.example.data.model.WorkPermitDraft
import com.example.data.model.WorkPermitFormState
import com.example.data.model.WorkPermitSubmission
import com.example.data.remote.AppsScriptSyncClient
import com.example.data.remote.BatchSyncResult
import com.example.data.remote.NetworkMonitor
import com.example.data.remote.RetryBackoffPolicy
import com.example.data.remote.SheetFilePayload
import com.example.data.remote.SheetStatsResponse
import com.example.data.remote.SheetSubmissionPayload
import com.example.platform.currentTimeMillis
import com.example.platform.formatSubmissionTimestamp
import kotlin.random.Random
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

class WorkPermitRepository(
    private val dao: WorkPermitDao,
    private val attachmentStorage: LocalAttachmentStorage,
    private val configStore: SheetConfigStore,
    private val syncClient: AppsScriptSyncClient,
    private val networkMonitor: NetworkMonitor,
    private val nowProvider: () -> Long = { currentTimeMillis() },
    private val jitterProvider: () -> Double = { Random.nextDouble(-1.0, 1.0) },
) {
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        encodeDefaults = true
    }

    private val attachmentListSerializer = ListSerializer(LocalAttachment.serializer())

    // Prevents duplicate sends when auto-reconnect sync and manual/submit sync overlap
    private val syncMutex = Mutex()

    val submissionsFlow: Flow<List<WorkPermitSubmission>> = dao.observeAll()
    val configFlow: Flow<SheetSyncConfig> = configStore.configFlow
    val themeModeFlow: Flow<AppThemeMode> = configStore.themeModeFlow

    val dashboardSummaryFlow: Flow<DashboardSummary> = combine(
        dao.observeTotalCount(),
        dao.observePendingCount(SyncStatus.SYNCED.name),
        dao.observeSyncedCount(SyncStatus.SYNCED.name),
        dao.observeFailedCount(SyncStatus.FAILED.name),
        dao.observeAll(),
    ) { total, pending, synced, failed, all ->
        val queuedOnly = (pending - failed).coerceAtLeast(0)
        val byDept = all.groupingBy { it.department }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }
        val byLevel = all.groupingBy { it.workLevel }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key to it.value }

        DashboardSummary(
            totalCount = total,
            pendingCount = pending,
            syncedCount = synced,
            failedCount = failed,
            queuedOnlyCount = queuedOnly,
            departmentBreakdown = byDept,
            workLevelBreakdown = byLevel,
            recentSubmissions = all.take(4),
        )
    }

    suspend fun importCapturedPhoto(photo: CapturedPhotoFile, displayPrefix: String): Result<LocalAttachment> =
        attachmentStorage.importCapturedPhoto(photo, displayPrefix)

    suspend fun importLocalFile(media: PickedMediaFile): Result<LocalAttachment> =
        attachmentStorage.importPickedMedia(media)

    suspend fun deleteLocalFile(attachment: LocalAttachment) {
        attachmentStorage.deleteAttachmentFile(attachment)
    }

    fun openAttachment(attachment: LocalAttachment): Boolean =
        attachmentStorage.openWithSystemViewer(attachment)

    suspend fun loadDraft(): WorkPermitFormState? {
        val draft = configStore.loadDraft() ?: return null
        val validDocs = draft.permitDocuments.filter { attachmentStorage.fileExists(it) }
        val validPhoto = draft.locationPhoto?.takeIf { attachmentStorage.fileExists(it) }
        return WorkPermitFormState(
            department = draft.department,
            signerName = draft.signerName,
            permitType = draft.permitType,
            permitTypeOther = draft.permitTypeOther,
            workLevel = draft.workLevel,
            workLocation = draft.workLocation,
            workDescription = draft.workDescription,
            startDateMillis = draft.startDateMillis,
            startDateFormatted = draft.startDateFormatted,
            endDateMillis = draft.endDateMillis,
            endDateFormatted = draft.endDateFormatted,
            permitDocuments = validDocs,
            locationPhoto = validPhoto,
            remarks = draft.remarks,
            draftSavedAtMillis = draft.updatedAtMillis,
        )
    }

    suspend fun saveDraft(state: WorkPermitFormState) {
        if (!state.hasAnyInput) {
            configStore.clearDraft()
            return
        }
        configStore.saveDraft(
            WorkPermitDraft(
                department = state.department,
                signerName = state.signerName,
                permitType = state.permitType,
                permitTypeOther = state.permitTypeOther,
                workLevel = state.workLevel,
                workLocation = state.workLocation,
                workDescription = state.workDescription,
                startDateMillis = state.startDateMillis,
                startDateFormatted = state.startDateFormatted,
                endDateMillis = state.endDateMillis,
                endDateFormatted = state.endDateFormatted,
                permitDocuments = state.permitDocuments,
                locationPhoto = state.locationPhoto,
                remarks = state.remarks,
                updatedAtMillis = nowProvider(),
            )
        )
    }

    suspend fun clearDraft() {
        configStore.clearDraft()
    }

    fun parsePermitDocuments(submission: WorkPermitSubmission): List<LocalAttachment> {
        return runCatching {
            json.decodeFromString(attachmentListSerializer, submission.permitDocumentsJson)
        }.getOrDefault(emptyList())
    }

    fun parseLocationPhoto(submission: WorkPermitSubmission): LocalAttachment? {
        if (submission.locationPhotoJson.isBlank()) return null
        return runCatching {
            json.decodeFromString(LocalAttachment.serializer(), submission.locationPhotoJson)
        }.getOrNull()
    }

    suspend fun saveAndOptionallySync(formState: WorkPermitFormState): WorkPermitSubmission {
        val docsJson = json.encodeToString(attachmentListSerializer, formState.permitDocuments)
        val photoJson = formState.locationPhoto?.let {
            json.encodeToString(LocalAttachment.serializer(), it)
        }.orEmpty()

        val config = configStore.getConfig()
        val isOnline = networkMonitor.isCurrentlyOnline()

        val (initialStatus, initialMessage) = when {
            config.appsScriptUrl.isBlank() -> {
                SyncStatus.LOCAL_ONLY.name to
                    "Tersimpan di database lokal. Atur URL Google Sheet agar data dapat dikirim."
            }
            !config.autoSyncOnSubmit -> {
                SyncStatus.QUEUED.name to
                    "Masuk antrean lokal (kirim otomatis dinonaktifkan)."
            }
            !isOnline -> {
                SyncStatus.QUEUED.name to
                    "Tidak ada koneksi internet. Masuk antrean lokal dan akan dikirim otomatis saat online."
            }
            else -> {
                SyncStatus.QUEUED.name to "Menyiapkan pengiriman ke Google Sheet..."
            }
        }

        val initial = WorkPermitSubmission(
            department = formState.department,
            signerName = formState.signerName.trim(),
            permitType = formState.permitType,
            permitTypeOther = formState.permitTypeOther.trim(),
            workLevel = formState.workLevel,
            workLocation = formState.workLocation.trim(),
            workDescription = formState.workDescription.trim(),
            startDateMillis = formState.startDateMillis ?: 0L,
            startDateFormatted = formState.startDateFormatted,
            endDateMillis = formState.endDateMillis ?: 0L,
            endDateFormatted = formState.endDateFormatted,
            permitDocumentsJson = docsJson,
            locationPhotoJson = photoJson,
            remarks = formState.remarks.trim(),
            syncStatus = initialStatus,
            syncMessage = initialMessage,
            createdAtMillis = nowProvider(),
        )

        val insertedId = dao.insert(initial)
        configStore.clearDraft()

        if (config.appsScriptUrl.isNotBlank() && config.autoSyncOnSubmit && isOnline) {
            syncSubmission(insertedId)
        }

        return dao.getById(insertedId) ?: initial.copy(id = insertedId)
    }

    suspend fun syncSubmission(submissionId: Long): Result<String> = syncMutex.withLock {
        syncSubmissionLocked(submissionId)
    }

    private suspend fun syncSubmissionLocked(submissionId: Long): Result<String> {
        val submission = dao.getById(submissionId)
            ?: return Result.failure(IllegalStateException("Data rekapan tidak ditemukan."))

        if (submission.syncStatus == SyncStatus.SYNCED.name) {
            return Result.success(submission.syncMessage.ifBlank { "Sudah terkirim ke Google Sheet." })
        }

        val config = configStore.getConfig()
        if (config.appsScriptUrl.isBlank()) {
            val msg = "URL Google Sheet belum diatur."
            dao.updateSyncResult(
                id = submissionId,
                status = SyncStatus.LOCAL_ONLY.name,
                message = msg,
                rowTimestamp = submission.sheetRowTimestamp,
                retryCount = submission.retryCount,
                lastSyncAttemptMillis = submission.lastSyncAttemptMillis,
            )
            return Result.failure(IllegalStateException(msg))
        }

        if (!networkMonitor.isCurrentlyOnline()) {
            val msg = "Offline — masuk antrean lokal dan akan dikirim otomatis saat koneksi kembali."
            dao.updateSyncResult(
                id = submissionId,
                status = SyncStatus.QUEUED.name,
                message = msg,
                rowTimestamp = submission.sheetRowTimestamp,
                retryCount = submission.retryCount,
                lastSyncAttemptMillis = submission.lastSyncAttemptMillis,
            )
            return Result.failure(IllegalStateException(msg))
        }

        val attemptTime = nowProvider()
        dao.updateSyncResult(
            id = submissionId,
            status = SyncStatus.SYNCING.name,
            message = "Mengirim data ke Google Sheet...",
            rowTimestamp = submission.sheetRowTimestamp,
            retryCount = submission.retryCount,
            lastSyncAttemptMillis = attemptTime,
        )

        val docs = parsePermitDocuments(submission)
        val locationPhoto = parseLocationPhoto(submission)

        val docPayloads = docs.map { doc ->
            val b64 = if (config.uploadFilesToOwnerDrive) {
                attachmentStorage.readAsBase64(doc).orEmpty()
            } else {
                ""
            }
            SheetFilePayload(
                fileName = doc.displayName,
                mimeType = doc.mimeType,
                sizeBytes = doc.sizeBytes,
                base64Data = b64,
            )
        }

        val photoPayload = locationPhoto?.let { photo ->
            val b64 = if (config.uploadFilesToOwnerDrive) {
                attachmentStorage.readAsBase64(photo).orEmpty()
            } else {
                ""
            }
            SheetFilePayload(
                fileName = photo.displayName,
                mimeType = photo.mimeType,
                sizeBytes = photo.sizeBytes,
                base64Data = b64,
            )
        }

        val timestampStr = formatSubmissionTimestamp(submission.createdAtMillis)

        val payload = SheetSubmissionPayload(
            localId = submission.id,
            submittedAt = timestampStr,
            departemen = submission.department,
            namaPenandatangan = submission.signerName,
            jenisIzinKerja = submission.resolvedPermitType,
            tingkatPekerjaan = submission.workLevel,
            lokasiPekerjaan = submission.workLocation,
            uraianPekerjaan = submission.workDescription,
            waktuMulaiBekerja = submission.startDateFormatted,
            waktuBerakhirBekerja = submission.endDateFormatted,
            keterangan = submission.remarks,
            uploadFilesToOwnerDrive = config.uploadFilesToOwnerDrive,
            dokumentasiIzinKerja = docPayloads,
            fotoLokasiIzinKerja = photoPayload,
        )

        val result = syncClient.submitToSheet(config.appsScriptUrl, payload)
        return result.fold(
            onSuccess = { resp ->
                val okMsg = resp.message ?: "Masuk ke Google Sheet"
                val rowTs = resp.timestamp ?: timestampStr
                dao.updateSyncResult(
                    id = submissionId,
                    status = SyncStatus.SYNCED.name,
                    message = okMsg,
                    rowTimestamp = rowTs,
                    retryCount = 0,
                    lastSyncAttemptMillis = attemptTime,
                )
                Result.success(okMsg)
            },
            onFailure = { err ->
                val stillOnline = networkMonitor.isCurrentlyOnline()
                if (!stillOnline) {
                    dao.updateSyncResult(
                        id = submissionId,
                        status = SyncStatus.QUEUED.name,
                        message = "Koneksi terputus saat mengirim. Masuk antrean otomatis.",
                        rowTimestamp = submission.sheetRowTimestamp,
                        retryCount = submission.retryCount,
                        lastSyncAttemptMillis = attemptTime,
                    )
                } else if (RetryBackoffPolicy.isTransientFailure(err)) {
                    val nextRetryCount = submission.retryCount + 1
                    val errMsg = if (nextRetryCount < RetryBackoffPolicy.MAX_AUTO_RETRIES) {
                        val delaySec = (RetryBackoffPolicy.computeDelayMillis(nextRetryCount) / 1000L)
                            .coerceAtLeast(1L)
                        "Gagal sementara (percobaan $nextRetryCount/${RetryBackoffPolicy.MAX_AUTO_RETRIES}). Coba ulang otomatis dalam $delaySec dtk."
                    } else {
                        "Gagal mengirim setelah ${RetryBackoffPolicy.MAX_AUTO_RETRIES} percobaan otomatis. Ketuk kirim ulang saat koneksi stabil."
                    }
                    dao.updateSyncResult(
                        id = submissionId,
                        status = SyncStatus.FAILED.name,
                        message = errMsg,
                        rowTimestamp = submission.sheetRowTimestamp,
                        retryCount = nextRetryCount,
                        lastSyncAttemptMillis = attemptTime,
                    )
                } else {
                    val errMsg = err.message ?: "Gagal terhubung ke Google Sheet"
                    dao.updateSyncResult(
                        id = submissionId,
                        status = SyncStatus.FAILED.name,
                        message = errMsg,
                        rowTimestamp = submission.sheetRowTimestamp,
                        retryCount = RetryBackoffPolicy.MAX_AUTO_RETRIES,
                        lastSyncAttemptMillis = attemptTime,
                    )
                }
                Result.failure(err)
            },
        )
    }

    suspend fun syncAllQueuedAndPending(): Pair<Int, Int> {
        val result = syncPendingWithBackoff(forceIgnoreBackoff = false)
        return result.successCount to result.failCount
    }

    suspend fun syncPendingWithBackoff(
        forceIgnoreBackoff: Boolean = false,
    ): BatchSyncResult = syncMutex.withLock {
        if (!networkMonitor.isCurrentlyOnline()) return@withLock BatchSyncResult()
        val config = configStore.getConfig()
        if (config.appsScriptUrl.isBlank()) return@withLock BatchSyncResult()

        val pending = dao.getByStatuses(
            listOf(
                SyncStatus.QUEUED.name,
                SyncStatus.LOCAL_ONLY.name,
                SyncStatus.FAILED.name,
            )
        )
        if (pending.isEmpty()) return@withLock BatchSyncResult()

        var successCount = 0
        var failCount = 0
        var skippedByBackoffCount = 0
        var earliestNextRetryDelayMs: Long? = null

        for (item in pending) {
            if (!networkMonitor.isCurrentlyOnline()) break

            val nowMillis = nowProvider()
            if (!forceIgnoreBackoff && !RetryBackoffPolicy.isEligibleForAutoRetry(item, nowMillis)) {
                skippedByBackoffCount++
                val remaining = RetryBackoffPolicy.remainingBackoffMillis(
                    submission = item,
                    nowMillis = nowMillis,
                    jitterFactor = jitterProvider(),
                )
                if (remaining > 0L) {
                    earliestNextRetryDelayMs = earliestNextRetryDelayMs?.let { minOf(it, remaining) } ?: remaining
                }
                continue
            }

            if (syncSubmissionLocked(item.id).isSuccess) {
                successCount++
            } else {
                failCount++
                val updated = dao.getById(item.id)
                if (updated != null &&
                    updated.syncStatus == SyncStatus.FAILED.name &&
                    updated.retryCount < RetryBackoffPolicy.MAX_AUTO_RETRIES
                ) {
                    val delayMs = RetryBackoffPolicy.computeDelayMillis(
                        retryCount = updated.retryCount,
                        jitterFactor = jitterProvider(),
                    )
                    if (delayMs > 0L) {
                        earliestNextRetryDelayMs = earliestNextRetryDelayMs?.let { minOf(it, delayMs) } ?: delayMs
                    }
                }
            }
        }

        BatchSyncResult(
            successCount = successCount,
            failCount = failCount,
            skippedByBackoffCount = skippedByBackoffCount,
            nextRetryDelayMillis = earliestNextRetryDelayMs,
        )
    }

    suspend fun deleteSubmission(submission: WorkPermitSubmission) {
        parsePermitDocuments(submission).forEach { attachmentStorage.deleteAttachmentFile(it) }
        parseLocationPhoto(submission)?.let { attachmentStorage.deleteAttachmentFile(it) }
        dao.deleteById(submission.id)
    }

    suspend fun saveSheetConfig(
        appsScriptUrl: String,
        autoSyncOnSubmit: Boolean,
        uploadFilesToOwnerDrive: Boolean,
    ) {
        configStore.saveConfig(appsScriptUrl, autoSyncOnSubmit, uploadFilesToOwnerDrive)
    }

    suspend fun saveThemeMode(mode: AppThemeMode) {
        configStore.saveThemeMode(mode)
    }

    suspend fun testConnection(appsScriptUrl: String): Result<String> {
        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Perangkat sedang offline. Aktifkan internet untuk tes koneksi."))
        }
        return syncClient.testConnection(appsScriptUrl)
    }

    suspend fun fetchDriveChartStats(): Result<SheetStatsResponse> {
        if (!networkMonitor.isCurrentlyOnline()) {
            return Result.failure(IllegalStateException("Perangkat sedang offline. Aktifkan internet untuk memuat diagram dari Google Drive."))
        }
        val config = configStore.getConfig()
        if (config.appsScriptUrl.isBlank()) {
            return Result.failure(IllegalStateException("URL Google Apps Script belum diatur."))
        }
        return syncClient.fetchSheetStats(config.appsScriptUrl)
    }
}
