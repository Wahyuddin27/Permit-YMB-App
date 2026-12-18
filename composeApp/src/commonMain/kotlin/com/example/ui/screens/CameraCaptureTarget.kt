package com.example.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.data.local.CapturedPhotoFile
import com.example.platform.PlatformContext

enum class CameraCaptureTarget(
    val title: String,
    val filePrefix: String,
) {
    PERMIT_DOCUMENT("Foto Dokumentasi Izin Kerja", "izin_doc"),
    LOCATION_PHOTO("Foto Lokasi Izin Kerja", "lokasi"),
}

@Composable
expect fun PlatformCameraCaptureScreen(
    target: CameraCaptureTarget,
    platformContext: PlatformContext,
    onPhotoConfirmed: (CapturedPhotoFile) -> Unit,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
)
