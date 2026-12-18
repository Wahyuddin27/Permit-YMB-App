package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.local.CapturedPhotoFile
import com.example.platform.PlatformContext
import com.example.platform.currentTimeMillis
import com.example.platform.findTopIosViewController
import com.example.platform.randomUuidString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.writeToFile
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIImagePickerController
import platform.UIKit.UIImagePickerControllerDelegateProtocol
import platform.UIKit.UIImagePickerControllerOriginalImage
import platform.UIKit.UIImagePickerControllerSourceType
import platform.UIKit.UINavigationControllerDelegateProtocol
import platform.darwin.NSObject

private var activeCameraDelegateRef: Any? = null

@Composable
actual fun PlatformCameraCaptureScreen(
    target: CameraCaptureTarget,
    platformContext: PlatformContext,
    onPhotoConfirmed: (CapturedPhotoFile) -> Unit,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val isCameraAvailable = remember {
        UIImagePickerController.isSourceTypeAvailable(
            UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
        )
    }
    var launchFailed by remember { mutableStateOf(false) }

    LaunchedEffect(target, isCameraAvailable) {
        if (!isCameraAvailable) return@LaunchedEffect
        val presenter = findTopIosViewController()
        if (presenter == null) {
            launchFailed = true
            return@LaunchedEffect
        }
        val picker = UIImagePickerController().apply {
            sourceType = UIImagePickerControllerSourceType.UIImagePickerControllerSourceTypeCamera
            allowsEditing = false
        }
        val delegate = object : NSObject(),
            UIImagePickerControllerDelegateProtocol,
            UINavigationControllerDelegateProtocol {
            override fun imagePickerController(
                picker: UIImagePickerController,
                didFinishPickingMediaWithInfo: Map<Any?, *>,
            ) {
                activeCameraDelegateRef = null
                picker.dismissViewControllerAnimated(true) {
                    val image = didFinishPickingMediaWithInfo[UIImagePickerControllerOriginalImage] as? UIImage
                    val jpegData = image?.let { UIImageJPEGRepresentation(it, 0.88) }
                    if (jpegData != null) {
                        val tempPath = "${NSTemporaryDirectory()}${target.filePrefix}_${currentTimeMillis()}_${randomUuidString()}.jpg"
                        if (jpegData.writeToFile(tempPath, atomically = true)) {
                            onPhotoConfirmed(CapturedPhotoFile(tempPath))
                        } else {
                            onClose()
                        }
                    } else {
                        onClose()
                    }
                }
            }

            override fun imagePickerControllerDidCancel(picker: UIImagePickerController) {
                activeCameraDelegateRef = null
                picker.dismissViewControllerAnimated(true) {
                    onClose()
                }
            }
        }
        activeCameraDelegateRef = delegate
        picker.delegate = delegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C1014))
            .windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PhotoCamera,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(56.dp),
            )
            Spacer(Modifier.size(16.dp))
            Text(
                text = if (!isCameraAvailable || launchFailed) {
                    "Kamera Tidak Tersedia"
                } else {
                    "Membuka Kamera ${target.title}..."
                },
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(8.dp))
            Text(
                text = if (!isCameraAvailable || launchFailed) {
                    "Perangkat atau simulator iOS tidak memiliki kamera aktif. Anda dapat memilih foto langsung dari galeri."
                } else {
                    "Ambil foto ${target.title}. Hasil foto disimpan lokal di perangkat."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.size(20.dp))
            Button(
                onClick = onFallbackToGallery,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
            ) {
                Text("Pilih Foto dari Galeri")
            }
            Spacer(Modifier.size(8.dp))
            TextButton(onClick = onClose) {
                Text("Kembali", color = Color.White)
            }
        }
    }
}
