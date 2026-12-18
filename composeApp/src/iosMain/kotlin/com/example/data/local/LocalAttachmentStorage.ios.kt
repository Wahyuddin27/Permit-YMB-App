package com.example.data.local

import com.example.data.model.LocalAttachment
import com.example.data.model.WorkPermitFormOptions
import com.example.platform.PlatformContext
import com.example.platform.currentTimeMillis
import com.example.platform.randomUuidString
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.base64EncodedStringWithOptions
import platform.Foundation.dataWithContentsOfFile
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentInteractionController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

actual class PickedMediaFile(
    val filePath: String,
    val displayName: String,
    val mimeType: String,
)

actual class CapturedPhotoFile(
    val filePath: String,
)

@OptIn(ExperimentalForeignApi::class)
actual class LocalAttachmentStorage actual constructor(
    private val context: PlatformContext,
) {
    private val fileManager = NSFileManager.defaultManager

    private val attachmentsDirPath: String
        get() {
            val dir = "${iosDocumentDirectoryPath()}/attachments"
            if (!fileManager.fileExistsAtPath(dir)) {
                fileManager.createDirectoryAtPath(
                    path = dir,
                    withIntermediateDirectories = true,
                    attributes = null,
                    error = null,
                )
            }
            return dir
        }

    actual suspend fun importPickedMedia(media: PickedMediaFile): Result<LocalAttachment> =
        withContext(Dispatchers.IO) {
            runCatching {
                val data = NSData.dataWithContentsOfFile(media.filePath)
                    ?: error("Tidak dapat membaca file \"${media.displayName}\".")
                val sizeBytes = data.length.toLong()
                if (sizeBytes > WorkPermitFormOptions.MAX_FILE_SIZE_BYTES) {
                    error("Ukuran file \"${media.displayName}\" melebihi batas maksimum 10 MB.")
                }

                val safeName = media.displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val id = randomUuidString()
                val targetPath = "$attachmentsDirPath/${id}_$safeName"

                if (fileManager.fileExistsAtPath(targetPath)) {
                    fileManager.removeItemAtPath(targetPath, error = null)
                }
                val copied = fileManager.copyItemAtPath(media.filePath, toPath = targetPath, error = null)
                if (!copied) {
                    error("Gagal menyalin file \"${media.displayName}\" ke penyimpanan lokal.")
                }

                LocalAttachment(
                    id = id,
                    displayName = media.displayName,
                    mimeType = media.mimeType,
                    sizeBytes = sizeBytes,
                    localFilePath = targetPath,
                )
            }
        }

    actual suspend fun importCapturedPhoto(
        photo: CapturedPhotoFile,
        displayPrefix: String,
    ): Result<LocalAttachment> = withContext(Dispatchers.IO) {
        runCatching {
            val data = NSData.dataWithContentsOfFile(photo.filePath)
                ?: error("File hasil foto kamera tidak ditemukan.")
            val sizeBytes = data.length.toLong()
            if (sizeBytes == 0L) {
                error("File hasil foto kamera kosong.")
            }
            if (sizeBytes > WorkPermitFormOptions.MAX_FILE_SIZE_BYTES) {
                error("Ukuran foto melebihi batas maksimum 10 MB.")
            }

            val id = randomUuidString()
            val timestampName = "${displayPrefix}_${currentTimeMillis()}.jpg"
            val targetPath = "$attachmentsDirPath/${id}_$timestampName"

            if (fileManager.fileExistsAtPath(targetPath)) {
                fileManager.removeItemAtPath(targetPath, error = null)
            }
            val copied = fileManager.copyItemAtPath(photo.filePath, toPath = targetPath, error = null)
            if (!copied) {
                error("Gagal menyimpan foto kamera.")
            }
            fileManager.removeItemAtPath(photo.filePath, error = null)

            LocalAttachment(
                id = id,
                displayName = timestampName,
                mimeType = "image/jpeg",
                sizeBytes = sizeBytes,
                localFilePath = targetPath,
            )
        }
    }

    actual fun fileExists(attachment: LocalAttachment): Boolean =
        fileManager.fileExistsAtPath(attachment.localFilePath)

    actual suspend fun readAsBase64(attachment: LocalAttachment): String? =
        withContext(Dispatchers.IO) {
            if (!fileManager.fileExistsAtPath(attachment.localFilePath)) return@withContext null
            val data = NSData.dataWithContentsOfFile(attachment.localFilePath) ?: return@withContext null
            data.base64EncodedStringWithOptions(0uL)
        }

    actual suspend fun deleteAttachmentFile(attachment: LocalAttachment) {
        withContext(Dispatchers.IO) {
            if (fileManager.fileExistsAtPath(attachment.localFilePath)) {
                fileManager.removeItemAtPath(attachment.localFilePath, error = null)
            }
        }
    }

    actual fun openWithSystemViewer(attachment: LocalAttachment): Boolean {
        if (!fileManager.fileExistsAtPath(attachment.localFilePath)) return false
        val fileUrl = NSURL.fileURLWithPath(attachment.localFilePath)
        val controller = UIDocumentInteractionController.interactionControllerWithURL(fileUrl)
        val rootView = topKeyWindow()?.rootViewController?.view ?: return false
        return controller.presentOptionsMenuFromRect(
            rect = rootView.bounds,
            inView = rootView,
            animated = true,
        )
    }

    private fun topKeyWindow(): UIWindow? {
        val scenes = UIApplication.sharedApplication.connectedScenes
        for (scene in scenes) {
            val windowScene = scene as? UIWindowScene ?: continue
            for (w in windowScene.windows) {
                val window = w as? UIWindow ?: continue
                if (window.isKeyWindow()) return window
            }
        }
        return null
    }
}
