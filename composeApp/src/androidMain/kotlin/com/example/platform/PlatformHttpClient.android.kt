package com.example.platform

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import java.io.IOException

actual fun createPlatformHttpClient(): HttpClient = HttpClient(OkHttp) {
    engine {
        config {
            followRedirects(true)
            followSslRedirects(true)
        }
    }
    install(HttpTimeout) {
        connectTimeoutMillis = 20_000L
        requestTimeoutMillis = 45_000L
        socketTimeoutMillis = 45_000L
    }
    followRedirects = true
}

actual fun isPlatformIoException(error: Throwable): Boolean =
    error is IOException || error is kotlinx.io.IOException
