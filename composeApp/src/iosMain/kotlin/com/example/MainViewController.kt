package com.example

import androidx.compose.ui.window.ComposeUIViewController
import com.example.platform.PlatformContext
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    IzinKerjaApp(platformContext = PlatformContext())
}
