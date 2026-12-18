package com.example.data.local

import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.data.model.LocalAttachment
import com.example.data.model.WorkPermitFormOptions
import com.example.platform.PlatformContext
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

actual class PickedMediaFile(val uri: Uri)

actual class CapturedPhotoFile(val file: File)

actual class LocalAttachmentStorage actual constructor(
    context: PlatformContext,
) {
    private val context = context.androidContext

    private val attachmentsDir: File
        get() = File(context.filesDir, "attachments").apply {
            if (!exists()) mkdirs()
        }

    private val cameraCacheDir: File
        get() = File(context.cacheDir, "camera").apply {
            if (!exists()) mkdirs()
        }

    fun createCameraOutputFile(prefix: String): File {
        return File(cameraCacheDir, "${prefix}_${System.currentTimeMillis()}.jpg")
    }

    actual suspend fun importPickedMedia(media: PickedMediaFile): Result<LocalAttachment> =
        copyFromUri(media.uri)

    actual suspend fun importCapturedPhoto(
        photo: CapturedPhotoFile,
        displayPrefix: String,
    ): Result<LocalAttachment> = importCapturedImageFile(photo.file, displayPrefix)

    suspend fun importCapturedImageFile(
        sourceFile: File,
        displayPrefix: String,
    ): Result<LocalAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            if (!sourceFile.exists() || sourceFile.length() == 0L) {
                error("File hasil foto kamera tidak ditemukan.")
            }
            if (sourceFile.length() > WorkPermitFormOptions.MAX_FILE_SIZE_BYTES) {
                error("Ukuran foto melebihi batas maksimum 10 MB.")
            }
            val id = UUID.randomUUID().toString()
            val timestampName = "${displayPrefix}_${System.currentTimeMillis()}.jpg"
            val targetFile = File(attachmentsDir, "${id}_$timestampName")
            sourceFile.copyTo(targetFile, overwrite = true)
            sourceFile.delete()

            LocalAttachment(
                id = id,
                displayName = timestampName,
                mimeType = "image/jpeg",
                sizeBytes = targetFile.length(),
                localFilePath = targetFile.absolutePath,
            )
        }
    }

    suspend fun copyFromUri(uri: Uri): Result<LocalAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver
            var displayName = "lampiran_${System.currentTimeMillis()}"
            var reportedSize = -1L

            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0) {
                            cursor.getString(nameIdx)?.takeIf { it.isNotBlank() }?.let {
                                displayName = it
                            }
                        }
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                            reportedSize = cursor.getLong(sizeIdx)
                        }
                    }
                }

            if (reportedSize > WorkPermitFormOptions.MAX_FILE_SIZE_BYTES) {
                error("Ukuran file \"$displayName\" melebihi batas maksimum 10 MB.")
            }

            val mimeType = resolver.getType(uri)
                ?: guessMimeType(displayName)
                ?: "application/octet-stream"

            val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val id = UUID.randomUUID().toString()
            val targetFile = File(attachmentsDir, "${id}_$safeName")

            resolver.openInputStream(uri)?.use { input ->
                targetFile.outputStream().use { output ->
                    val buffer = ByteArray(8 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        total += read
                        if (total > WorkPermitFormOptions.MAX_FILE_SIZE_BYTES) {
                            targetFile.delete()
                            error("Ukuran file \"$displayName\" melebihi batas maksimum 10 MB.")
                        }
                        output.write(buffer, 0, read)
                    }
                }
            } ?: error("Tidak dapat membaca file yang dipilih.")

            LocalAttachment(
                id = id,
                displayName = displayName,
                mimeType = mimeType,
                sizeBytes = targetFile.length(),
                localFilePath = targetFile.absolutePath,
            )
        }
    }

    actual fun fileExists(attachment: LocalAttachment): Boolean = File(attachment.localFilePath).exists()

    actual suspend fun readAsBase64(attachment: LocalAttachment): String? = withContext(Dispatchers.IO) {
        val file = File(attachment.localFilePath)
        if (!file.exists()) return@withContext null
        val bytes = file.readBytes()
        Base64.encodeToString(bytes, Base64.NO_WRAP)
    }

    actual suspend fun deleteAttachmentFile(attachment: LocalAttachment) {
        withContext(Dispatchers.IO) {
            runCatching {
                val file = File(attachment.localFilePath)
                if (file.exists()) file.delete()
            }
        }
    }

    actual fun openWithSystemViewer(attachment: LocalAttachment): Boolean {
        val file = File(attachment.localFilePath)
        if (!file.exists()) return false
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, attachment.mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(Intent.createChooser(intent, "Buka lampiran").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            })
            true
        }.getOrDefault(false)
    }

    private fun guessMimeType(fileName: String): String? {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return if (ext.isNotEmpty()) {
            MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
        } else {
            null
        }
    }
}
