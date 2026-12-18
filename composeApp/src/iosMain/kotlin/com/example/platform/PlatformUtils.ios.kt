package com.example.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import platform.Foundation.NSUUID
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

actual fun randomUuidString(): String = NSUUID().UUIDString()

@Composable
actual fun PlatformBackHandler(
    enabled: Boolean,
    onBack: () -> Unit,
) {
    // iOS uses system swipe / top navigation rather than hardware back key
}

@Composable
actual fun PlatformSystemBarThemeEffect(isDarkTheme: Boolean) {
    SideEffect {
        val style = if (isDarkTheme) {
            UIUserInterfaceStyle.UIUserInterfaceStyleDark
        } else {
            UIUserInterfaceStyle.UIUserInterfaceStyleLight
        }
        val scenes = UIApplication.sharedApplication.connectedScenes
        for (scene in scenes) {
            val windowScene = scene as? UIWindowScene ?: continue
            for (w in windowScene.windows) {
                val window = w as? UIWindow ?: continue
                window.overrideUserInterfaceStyle = style
            }
        }
    }
}
