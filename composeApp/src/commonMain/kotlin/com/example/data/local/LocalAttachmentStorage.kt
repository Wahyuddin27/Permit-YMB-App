package com.example.data.local

import com.example.data.model.LocalAttachment
import com.example.platform.PlatformContext
import kotlin.math.roundToLong

expect class PickedMediaFile
expect class CapturedPhotoFile

expect class LocalAttachmentStorage(context: PlatformContext) {
    suspend fun importPickedMedia(media: PickedMediaFile): Result<LocalAttachment>
    suspend fun importCapturedPhoto(photo: CapturedPhotoFile, displayPrefix: String): Result<LocalAttachment>
    fun fileExists(attachment: LocalAttachment): Boolean
    suspend fun readAsBase64(attachment: LocalAttachment): String?
    suspend fun deleteAttachmentFile(attachment: LocalAttachment)
    fun openWithSystemViewer(attachment: LocalAttachment): Boolean
}

object AttachmentFormatters {
    fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes B"
            bytes < 1024L * 1024L -> {
                val tenths = ((bytes / 1024.0) * 10.0).roundToLong()
                "${tenths / 10}.${tenths % 10} KB"
            }
            else -> {
                val hundredths = ((bytes / (1024.0 * 1024.0)) * 100.0).roundToLong()
                val dec = (hundredths % 100).toString().padStart(2, '0')
                "${hundredths / 100}.$dec MB"
            }
        }
    }
}
