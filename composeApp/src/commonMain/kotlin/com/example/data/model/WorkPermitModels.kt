package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.data.local.SheetConfigStore
import com.example.platform.currentTimeMillis
import kotlinx.serialization.Serializable

/**
 * Exact options matching the Work Permit domain:
 * "REKAPAN CATATAN IZIN KERJA [ 作业许可证记录汇总 ]"
 */
object WorkPermitFormOptions {
    val departments = listOf(
        "Konstruksi 1",
        "Konstruksi 2",
        "Konstruksi 3",
        "Perawatan Konstruksi",
        "Perawatan Jalan",
        "[ IELT ] Instalasi Elektrik",
        "Pusat Teknologi Proyek",
    )

    const val PERMIT_TYPE_OTHER = "Yang lain"

    val permitTypes = listOf(
        "Pekerjaan Panas",
        "Pekerjaan Ketinggian",
        "Pekerjaan Ruang Terbatas",
        "Pekerjaan Blind Flange",
        "Pekerjaan Pemutusan Jalan",
        "Pekerjaan Pengangkatan",
        "Pekerjaan Listrik Sementara",
        "Pekerjaan Penggalian Tanah",
        "Pekerjaan Perbaikan",
    )

    val workLevels = listOf(
        "Tingkat 1",
        "Tingkat 2",
        "Tingkat 3",
        "Tingkat Khusus",
        "Tingkat Umum",
    )

    const val MAX_PERMIT_DOCS = 5
    const val MAX_FILE_SIZE_BYTES = 10L * 1024L * 1024L // 10 MB per file
}

@Serializable
data class LocalAttachment(
    val id: String,
    val displayName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val localFilePath: String,
)

@Serializable
data class WorkPermitDraft(
    val department: String = "",
    val signerName: String = "",
    val permitType: String = "",
    val permitTypeOther: String = "",
    val workLevel: String = "",
    val workLocation: String = "",
    val workDescription: String = "",
    val startDateMillis: Long? = null,
    val startDateFormatted: String = "",
    val endDateMillis: Long? = null,
    val endDateFormatted: String = "",
    val permitDocuments: List<LocalAttachment> = emptyList(),
    val locationPhoto: LocalAttachment? = null,
    val remarks: String = "",
    val updatedAtMillis: Long = currentTimeMillis(),
)

enum class SyncStatus(val label: String) {
    LOCAL_ONLY("Tersimpan Lokal"),
    QUEUED("Dalam Antrean"),
    SYNCING("Mengirim ke Sheet..."),
    SYNCED("Terkirim ke Sheet"),
    FAILED("Gagal Kirim"),
}

enum class AppThemeMode(val label: String) {
    SYSTEM("Sistem"),
    LIGHT("Terang"),
    DARK("Gelap"),
}

@Entity(tableName = "work_permit_submissions")
data class WorkPermitSubmission(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val email: String = "",
    val department: String,
    val signerName: String,
    val permitType: String,
    val permitTypeOther: String = "",
    val workLevel: String,
    val workLocation: String,
    val workDescription: String,
    val startDateMillis: Long,
    val startDateFormatted: String,
    val endDateMillis: Long,
    val endDateFormatted: String,
    val permitDocumentsJson: String,
    val locationPhotoJson: String,
    val remarks: String = "",
    val syncStatus: String = SyncStatus.QUEUED.name,
    val syncMessage: String = "",
    val sheetRowTimestamp: String = "",
    val retryCount: Int = 0,
    val lastSyncAttemptMillis: Long? = null,
    val createdAtMillis: Long = currentTimeMillis(),
) {
    val resolvedPermitType: String
        get() = if (permitType == WorkPermitFormOptions.PERMIT_TYPE_OTHER && permitTypeOther.isNotBlank()) {
            "Yang lain: ${permitTypeOther.trim()}"
        } else {
            permitType
        }
}

data class FormFieldErrors(
    val departmentError: String? = null,
    val signerNameError: String? = null,
    val permitTypeError: String? = null,
    val permitTypeOtherError: String? = null,
    val workLevelError: String? = null,
    val workLocationError: String? = null,
    val workDescriptionError: String? = null,
    val startDateError: String? = null,
    val endDateError: String? = null,
    val permitDocsError: String? = null,
    val locationPhotoError: String? = null,
) {
    val hasErrors: Boolean
        get() = listOf(
            departmentError,
            signerNameError,
            permitTypeError,
            permitTypeOtherError,
            workLevelError,
            workLocationError,
            workDescriptionError,
            startDateError,
            endDateError,
            permitDocsError,
            locationPhotoError,
        ).any { it != null }
}

data class WorkPermitFormState(
    val department: String = "",
    val signerName: String = "",
    val permitType: String = "",
    val permitTypeOther: String = "",
    val workLevel: String = "",
    val workLocation: String = "",
    val workDescription: String = "",
    val startDateMillis: Long? = null,
    val startDateFormatted: String = "",
    val endDateMillis: Long? = null,
    val endDateFormatted: String = "",
    val permitDocuments: List<LocalAttachment> = emptyList(),
    val locationPhoto: LocalAttachment? = null,
    val remarks: String = "",
    val errors: FormFieldErrors = FormFieldErrors(),
    val isSubmitting: Boolean = false,
    val draftSavedAtMillis: Long? = null,
) {
    val isStep1Complete: Boolean
        get() = department.isNotBlank() && signerName.isNotBlank()

    val isStep2Complete: Boolean
        get() = permitType.isNotBlank() &&
            (permitType != WorkPermitFormOptions.PERMIT_TYPE_OTHER || permitTypeOther.isNotBlank()) &&
            workLevel.isNotBlank()

    val isStep3Complete: Boolean
        get() = workLocation.isNotBlank() &&
            workDescription.isNotBlank() &&
            startDateMillis != null &&
            endDateMillis != null &&
            endDateMillis >= startDateMillis

    val isStep4Complete: Boolean
        get() = permitDocuments.isNotEmpty() && locationPhoto != null

    val isAllRequiredValid: Boolean
        get() = isStep1Complete && isStep2Complete && isStep3Complete && isStep4Complete

    val completedRequiredCount: Int
        get() {
            var count = 0
            if (department.isNotBlank()) count++
            if (signerName.trim().isNotBlank()) count++
            if (permitType.isNotBlank() && (permitType != WorkPermitFormOptions.PERMIT_TYPE_OTHER || permitTypeOther.trim().isNotBlank())) count++
            if (workLevel.isNotBlank()) count++
            if (workLocation.trim().isNotBlank()) count++
            if (workDescription.trim().isNotBlank()) count++
            if (startDateMillis != null) count++
            if (endDateMillis != null && (startDateMillis == null || endDateMillis >= startDateMillis)) count++
            if (permitDocuments.isNotEmpty()) count++
            if (locationPhoto != null) count++
            return count
        }

    val totalRequiredCount: Int get() = 10

    val hasAnyInput: Boolean
        get() = department.isNotBlank() ||
            signerName.isNotBlank() ||
            permitType.isNotBlank() ||
            permitTypeOther.isNotBlank() ||
            workLevel.isNotBlank() ||
            workLocation.isNotBlank() ||
            workDescription.isNotBlank() ||
            startDateMillis != null ||
            endDateMillis != null ||
            permitDocuments.isNotEmpty() ||
            locationPhoto != null ||
            remarks.isNotBlank()
}

data class SheetSyncConfig(
    val appsScriptUrl: String = SheetConfigStore.DEFAULT_APPS_SCRIPT_URL,
    val autoSyncOnSubmit: Boolean = true,
    val uploadFilesToOwnerDrive: Boolean = true,
)

data class DashboardSummary(
    val totalCount: Int = 0,
    val pendingCount: Int = 0,
    val syncedCount: Int = 0,
    val failedCount: Int = 0,
    val queuedOnlyCount: Int = 0,
    val departmentBreakdown: List<Pair<String, Int>> = emptyList(),
    val workLevelBreakdown: List<Pair<String, Int>> = emptyList(),
    val recentSubmissions: List<WorkPermitSubmission> = emptyList(),
) {
    val syncProgress: Float
        get() = if (totalCount == 0) 0f else syncedCount.toFloat() / totalCount.toFloat()
}
