package com.example.platform

import io.ktor.client.HttpClient

expect fun createPlatformHttpClient(): HttpClient

expect fun isPlatformIoException(error: Throwable): Boolean
