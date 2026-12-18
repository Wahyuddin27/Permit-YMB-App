package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.example.data.local.PickedMediaFile
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToFile
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeContent
import platform.UniformTypeIdentifiers.UTTypeData
import platform.UniformTypeIdentifiers.UTTypeImage
import platform.UniformTypeIdentifiers.UTTypePDF
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_group_create
import platform.darwin.dispatch_group_enter
import platform.darwin.dispatch_group_leave
import platform.darwin.dispatch_group_notify

private var activePickerDelegateRef: Any? = null

internal fun findTopIosViewController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes
    var root: UIViewController? = null
    for (scene in scenes) {
        val windowScene = scene as? UIWindowScene ?: continue
        for (w in windowScene.windows) {
            val window = w as? UIWindow ?: continue
            if (window.isKeyWindow()) {
                root = window.rootViewController
                break
            }
        }
        if (root != null) break
    }
    var current = root
    while (current?.presentedViewController != null) {
        current = current.presentedViewController
    }
    return current
}

@Composable
actual fun rememberPermitDocsLauncher(
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit {
    return remember(onPicked) {
        {
            val presenter = findTopIosViewController() ?: return@remember
            val types = listOf(UTTypePDF, UTTypeImage, UTTypeContent, UTTypeData)
            val picker = UIDocumentPickerViewController(
                forOpeningContentTypes = types,
                asCopy = true,
            ).apply {
                allowsMultipleSelection = true
            }
            val delegate = object : NSObject(), UIDocumentPickerDelegateProtocol {
                override fun documentPicker(
                    controller: UIDocumentPickerViewController,
                    didPickDocumentsAtURLs: List<*>,
                ) {
                    activePickerDelegateRef = null
                    val results = didPickDocumentsAtURLs.mapNotNull { item ->
                        val url = item as? NSURL ?: return@mapNotNull null
                        val path = url.path ?: return@mapNotNull null
                        val name = url.lastPathComponent ?: "dokumen_${currentTimeMillis()}"
                        PickedMediaFile(
                            filePath = path,
                            displayName = name,
                            mimeType = guessMimeFromFileName(name),
                        )
                    }
                    onPicked(results)
                }

                override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                    activePickerDelegateRef = null
                }
            }
            activePickerDelegateRef = delegate
            picker.delegate = delegate
            presenter.presentViewController(picker, animated = true, completion = null)
        }
    }
}

@Composable
actual fun rememberPermitImagesLauncher(
    maxItems: Int,
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit {
    return remember(maxItems, onPicked) {
        {
            presentIosPhotoPicker(
                selectionLimit = maxItems.coerceAtLeast(1),
                onComplete = onPicked,
            )
        }
    }
}

@Composable
actual fun rememberLocationPhotoLauncher(
    onPicked: (PickedMediaFile?) -> Unit,
): () -> Unit {
    return remember(onPicked) {
        {
            presentIosPhotoPicker(selectionLimit = 1) { picked ->
                onPicked(picked.firstOrNull())
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun presentIosPhotoPicker(
    selectionLimit: Int,
    onComplete: (List<PickedMediaFile>) -> Unit,
) {
    val presenter = findTopIosViewController() ?: return
    val config = PHPickerConfiguration().apply {
        this.selectionLimit = selectionLimit.toLong()
        this.filter = PHPickerFilter.imagesFilter()
    }
    val picker = PHPickerViewController(configuration = config)
    val delegate = object : NSObject(), PHPickerViewControllerDelegateProtocol {
        override fun picker(
            picker: PHPickerViewController,
            didFinishPicking: List<*>,
        ) {
            picker.dismissViewControllerAnimated(true, completion = null)
            if (didFinishPicking.isEmpty()) {
                activePickerDelegateRef = null
                return
            }

            val pickedFiles = mutableListOf<PickedMediaFile>()
            val group = dispatch_group_create()

            didFinishPicking.forEachIndexed { index, raw ->
                val result = raw as? PHPickerResult ?: return@forEachIndexed
                val provider = result.itemProvider
                val typeIdentifier = UTTypeImage.identifier
                if (provider.hasItemConformingToTypeIdentifier(typeIdentifier)) {
                    dispatch_group_enter(group)
                    provider.loadFileRepresentationForTypeIdentifier(typeIdentifier) { url, _ ->
                        if (url != null) {
                            val data = NSData.dataWithContentsOfURL(url)
                            if (data != null) {
                                val fileName = url.lastPathComponent
                                    ?: "foto_${currentTimeMillis()}_$index.jpg"
                                val tempPath = "${NSTemporaryDirectory()}${randomUuidString()}_$fileName"
                                data.writeToFile(tempPath, atomically = true)
                                val mime = guessMimeFromFileName(fileName)
                                pickedFiles.add(
                                    PickedMediaFile(
                                        filePath = tempPath,
                                        displayName = fileName,
                                        mimeType = mime,
                                    )
                                )
                            }
                        }
                        dispatch_group_leave(group)
                    }
                }
            }

            dispatch_group_notify(group, dispatch_get_main_queue()) {
                activePickerDelegateRef = null
                dispatch_async(dispatch_get_main_queue()) {
                    onComplete(pickedFiles.toList())
                }
            }
        }
    }
    activePickerDelegateRef = delegate
    picker.delegate = delegate
    presenter.presentViewController(picker, animated = true, completion = null)
}

private fun guessMimeFromFileName(name: String): String {
    return when (name.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "heic", "heif" -> "image/heic"
        "jpg", "jpeg" -> "image/jpeg"
        "doc" -> "application/msword"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xls" -> "application/vnd.ms-excel"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "dwg" -> "application/acad"
        "dxf" -> "application/dxf"
        else -> if (NSFileManager.defaultManager.fileExistsAtPath(name)) {
            "application/octet-stream"
        } else {
            "image/jpeg"
        }
    }
}
