package com.example.platform

import androidx.compose.runtime.Composable

expect fun randomUuidString(): String

@Composable
expect fun PlatformBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
)

@Composable
expect fun PlatformSystemBarThemeEffect(isDarkTheme: Boolean)
