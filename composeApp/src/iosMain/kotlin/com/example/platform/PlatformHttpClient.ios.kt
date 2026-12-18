package com.example.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout

actual fun createPlatformHttpClient(): HttpClient = HttpClient(Darwin) {
    install(HttpTimeout) {
        connectTimeoutMillis = 20_000L
        requestTimeoutMillis = 45_000L
        socketTimeoutMillis = 45_000L
    }
    followRedirects = true
}

actual fun isPlatformIoException(error: Throwable): Boolean {
    if (error is kotlinx.io.IOException) return true
    val msg = error.message.orEmpty()
    return msg.contains("NSURLError", ignoreCase = true) ||
        msg.contains("network", ignoreCase = true) ||
        msg.contains("timed out", ignoreCase = true) ||
        msg.contains("offline", ignoreCase = true)
}
