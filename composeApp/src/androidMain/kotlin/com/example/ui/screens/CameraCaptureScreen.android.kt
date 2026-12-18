package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.compose.AsyncImage
import com.example.data.local.CapturedPhotoFile
import com.example.data.local.LocalAttachmentStorage
import com.example.platform.PlatformContext
import java.io.File

@Composable
actual fun PlatformCameraCaptureScreen(
    target: CameraCaptureTarget,
    platformContext: PlatformContext,
    onPhotoConfirmed: (CapturedPhotoFile) -> Unit,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
) {
    val storage = remember(platformContext) { LocalAttachmentStorage(platformContext) }
    CameraCaptureScreen(
        target = target,
        createOutputFile = storage::createCameraOutputFile,
        onPhotoConfirmed = { file -> onPhotoConfirmed(CapturedPhotoFile(file)) },
        onFallbackToGallery = onFallbackToGallery,
        onClose = onClose,
        modifier = modifier,
    )
}

@Composable
fun CameraCaptureScreen(
    target: CameraCaptureTarget,
    createOutputFile: (String) -> File,
    onPhotoConfirmed: (File) -> Unit,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    var capturedFile by remember { mutableStateOf<File?>(null) }
    var useBackCamera by remember { mutableStateOf(true) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isCapturing by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }

    BackHandler {
        capturedFile?.delete()
        onClose()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0C1014))
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        if (!hasCameraPermission) {
            PermissionDeniedContent(
                targetTitle = target.title,
                onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    runCatching { context.startActivity(intent) }
                },
                onFallbackToGallery = onFallbackToGallery,
                onClose = onClose,
            )
            return@Box
        }

        val reviewFile = capturedFile
        if (reviewFile != null) {
            Box(modifier = Modifier.fillMaxSize()) {
                AsyncImage(
                    model = reviewFile.absolutePath,
                    contentDescription = "Pratinjau foto ${target.title}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )

                Surface(
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = {
                            reviewFile.delete()
                            capturedFile = null
                            onClose()
                        }) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup", tint = Color.White)
                        }
                        Text(
                            text = "Pratinjau • ${target.title}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                        )
                        Spacer(Modifier.size(48.dp))
                    }
                }

                Surface(
                    color = Color.Black.copy(alpha = 0.78f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = {
                                reviewFile.delete()
                                capturedFile = null
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("camera_retake_button"),
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Ulangi")
                        }

                        Button(
                            onClick = {
                                capturedFile = null
                                onPhotoConfirmed(reviewFile)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("camera_confirm_button"),
                        ) {
                            Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("Gunakan Foto")
                        }
                    }
                }
            }
        } else {
            val previewView = remember {
                PreviewView(context).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                }
            }
            val imageCapture = remember(flashMode) {
                ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(flashMode)
                    .build()
            }

            LaunchedEffect(useBackCamera, flashMode) {
                val providerFuture = ProcessCameraProvider.getInstance(context)
                providerFuture.addListener(
                    {
                        runCatching {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            val preferredSelector = if (useBackCamera) {
                                CameraSelector.DEFAULT_BACK_CAMERA
                            } else {
                                CameraSelector.DEFAULT_FRONT_CAMERA
                            }
                            val selectorToUse = when {
                                cameraProvider.hasCamera(preferredSelector) -> preferredSelector
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                                cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                                else -> error("Perangkat ini tidak memiliki kamera yang aktif.")
                            }

                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                selectorToUse,
                                preview,
                                imageCapture,
                            )
                            cameraError = null
                        }.onFailure { err ->
                            cameraError = err.message ?: "Kamera gagal diinisialisasi."
                        }
                    },
                    ContextCompat.getMainExecutor(context),
                )
            }

            if (cameraError != null) {
                CameraUnavailableContent(
                    errorMessage = cameraError.orEmpty(),
                    onFallbackToGallery = onFallbackToGallery,
                    onClose = onClose,
                )
            } else {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize(),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.55f))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier.testTag("camera_close_button"),
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Tutup kamera", tint = Color.White)
                        }

                        Text(
                            text = target.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Row {
                            IconButton(
                                onClick = {
                                    flashMode = when (flashMode) {
                                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                                        else -> ImageCapture.FLASH_MODE_AUTO
                                    }
                                },
                                modifier = Modifier.testTag("camera_flash_button"),
                            ) {
                                Icon(
                                    imageVector = when (flashMode) {
                                        ImageCapture.FLASH_MODE_ON -> Icons.Filled.FlashOn
                                        ImageCapture.FLASH_MODE_OFF -> Icons.Filled.FlashOff
                                        else -> Icons.Filled.FlashAuto
                                    },
                                    contentDescription = "Mode flash",
                                    tint = Color.White,
                                )
                            }

                            IconButton(
                                onClick = { useBackCamera = !useBackCamera },
                                modifier = Modifier.testTag("camera_switch_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Cameraswitch,
                                    contentDescription = "Ganti kamera depan/belakang",
                                    tint = Color.White,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(50),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF6DD59E),
                                    modifier = Modifier.size(12.dp),
                                )
                                Text(
                                    text = "Foto disimpan lokal • Bukan ke Google Drive Anda",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.65f))
                        .padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onFallbackToGallery,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
                    ) {
                        Text("Galeri")
                    }

                    Surface(
                        onClick = {
                            if (isCapturing) return@Surface
                            isCapturing = true
                            val outFile = createOutputFile(target.filePrefix)
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(outFile).build()
                            imageCapture.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isCapturing = false
                                        capturedFile = outFile
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isCapturing = false
                                        outFile.delete()
                                        cameraError = exception.message ?: "Gagal mengambil foto."
                                    }
                                },
                            )
                        },
                        enabled = !isCapturing,
                        shape = CircleShape,
                        color = Color.Transparent,
                        border = BorderStroke(4.dp, Color.White),
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .testTag("camera_shutter_button"),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(7.dp)
                                .clip(CircleShape)
                                .background(Color.White),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isCapturing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.5.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.PhotoCamera,
                                    contentDescription = "Ambil Foto",
                                    tint = Color(0xFF17202A),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }

                    Spacer(Modifier.size(64.dp))
                }
            }
        }
    }
}

@Composable
private fun PermissionDeniedContent(
    targetTitle: String,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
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
            text = "Izin Kamera Diperlukan",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = "Untuk mengambil $targetTitle langsung di aplikasi, izinkan akses kamera. Foto disimpan lokal di aplikasi, bukan di Google Drive Anda.",
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(24.dp))
        Button(
            onClick = onRequestPermission,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("camera_grant_permission_button"),
        ) {
            Text("Izinkan Kamera")
        }
        Spacer(Modifier.size(10.dp))
        OutlinedButton(
            onClick = onOpenSettings,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text("Buka Pengaturan Aplikasi")
        }
        Spacer(Modifier.size(10.dp))
        TextButton(
            onClick = onFallbackToGallery,
            colors = ButtonDefaults.textButtonColors(contentColor = Color(0xFF6DD59E)),
        ) {
            Text("Pilih Foto dari Galeri Saja")
        }
        TextButton(
            onClick = onClose,
            colors = ButtonDefaults.textButtonColors(contentColor = Color.White.copy(alpha = 0.7f)),
        ) {
            Text("Kembali ke Formulir")
        }
    }
}

@Composable
private fun CameraUnavailableContent(
    errorMessage: String,
    onFallbackToGallery: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.PhotoCamera,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.8f),
            modifier = Modifier.size(48.dp),
        )
        Spacer(Modifier.size(14.dp))
        Text(
            text = "Kamera Tidak Dapat Dibuka",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.size(8.dp))
        Text(
            text = errorMessage,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.75f),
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
        TextButton(
            onClick = onClose,
            colors = ButtonDefaults.textButtonColors(contentColor = Color.White),
        ) {
            Text("Kembali")
        }
    }
}
