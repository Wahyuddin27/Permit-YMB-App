package com.example.platform

import androidx.compose.runtime.Composable
import com.example.data.local.PickedMediaFile

@Composable
expect fun rememberPermitDocsLauncher(
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit

@Composable
expect fun rememberPermitImagesLauncher(
    maxItems: Int,
    onPicked: (List<PickedMediaFile>) -> Unit,
): () -> Unit

@Composable
expect fun rememberLocationPhotoLauncher(
    onPicked: (PickedMediaFile?) -> Unit,
): () -> Unit
