package com.example.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.example.data.local.PickedMediaFile

private val PERMIT_DOC_MIME_TYPES = arrayOf(
    "application/pdf",
    "image/*",
    "application/msword",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "application/vnd.ms-excel",
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/acad",
    "application/dxf",
    "*/*",
)

@Composable
actual fun rememberPermitDocsLauncher(
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        onPicked(uris.map { PickedMediaFile(it) })
    }
    return {
        launcher.launch(PERMIT_DOC_MIME_TYPES)
    }
}

@Composable
actual fun rememberPermitImagesLauncher(
    maxItems: Int,
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems.coerceAtLeast(2)),
    ) { uris ->
        onPicked(uris.map { PickedMediaFile(it) })
    }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}

@Composable
actual fun rememberLocationPhotoLauncher(
    onPicked: (PickedMediaFile?) -> Unit,
): () -> Unit {
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        onPicked(uri?.let { PickedMediaFile(it) })
    }
    return {
        launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
}
