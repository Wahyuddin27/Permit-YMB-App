package com.example.data.remote

import com.example.platform.PlatformContext
import kotlinx.coroutines.flow.StateFlow

expect open class NetworkMonitor(context: PlatformContext) {
    open val isOnline: StateFlow<Boolean>
    open fun isCurrentlyOnline(): Boolean
    fun unregister()
}
