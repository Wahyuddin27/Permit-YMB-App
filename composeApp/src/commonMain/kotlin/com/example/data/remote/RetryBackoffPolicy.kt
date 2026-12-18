package com.example.data.remote

import com.example.data.model.SyncStatus
import com.example.data.model.WorkPermitSubmission
import com.example.platform.isPlatformIoException
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong

data class BatchSyncResult(
    val successCount: Int = 0,
    val failCount: Int = 0,
    val skippedByBackoffCount: Int = 0,
    val nextRetryDelayMillis: Long? = null,
)

object RetryBackoffPolicy {
    const val INITIAL_BACKOFF_MS = 5_000L
    const val MAX_BACKOFF_MS = 300_000L
    const val BACKOFF_MULTIPLIER = 2.0
    const val JITTER_RATIO = 0.20
    const val MAX_AUTO_RETRIES = 6

    fun computeDelayMillis(
        retryCount: Int,
        jitterFactor: Double = 0.0,
    ): Long {
        if (retryCount <= 0) return 0L
        val exponent = (retryCount - 1).coerceAtMost(10)
        val rawDelay = INITIAL_BACKOFF_MS * BACKOFF_MULTIPLIER.pow(exponent.toDouble())
        val cappedBase = min(rawDelay.roundToLong(), MAX_BACKOFF_MS)
        val clampedJitter = jitterFactor.coerceIn(-1.0, 1.0)
        val jitterOffset = (cappedBase * JITTER_RATIO * clampedJitter).roundToLong()
        return (cappedBase + jitterOffset).coerceIn(1_000L, MAX_BACKOFF_MS)
    }

    fun nextRetryAtMillis(
        retryCount: Int,
        lastAttemptMillis: Long?,
        jitterFactor: Double = 0.0,
    ): Long {
        if (retryCount <= 0 || lastAttemptMillis == null) return 0L
        return lastAttemptMillis + computeDelayMillis(retryCount, jitterFactor)
    }

    fun remainingBackoffMillis(
        submission: WorkPermitSubmission,
        nowMillis: Long,
        jitterFactor: Double = 0.0,
    ): Long {
        if (submission.retryCount <= 0 || submission.lastSyncAttemptMillis == null) return 0L
        if (submission.retryCount >= MAX_AUTO_RETRIES) return -1L
        val dueAt = nextRetryAtMillis(
            retryCount = submission.retryCount,
            lastAttemptMillis = submission.lastSyncAttemptMillis,
            jitterFactor = jitterFactor,
        )
        return (dueAt - nowMillis).coerceAtLeast(0L)
    }

    fun isEligibleForAutoRetry(
        submission: WorkPermitSubmission,
        nowMillis: Long,
    ): Boolean {
        return when (submission.syncStatus) {
            SyncStatus.LOCAL_ONLY.name -> true
            SyncStatus.QUEUED.name -> {
                if (submission.retryCount <= 0) {
                    true
                } else {
                    submission.retryCount < MAX_AUTO_RETRIES &&
                        remainingBackoffMillis(submission, nowMillis) == 0L
                }
            }
            SyncStatus.FAILED.name -> {
                submission.retryCount < MAX_AUTO_RETRIES &&
                    remainingBackoffMillis(submission, nowMillis) == 0L
            }
            else -> false
        }
    }

    fun isTransientFailure(error: Throwable): Boolean {
        return when {
            error is PermanentSyncException -> false
            error is AppsScriptHttpException -> error.statusCode == 408 ||
                error.statusCode == 429 ||
                error.statusCode in 500..599
            error is HttpRequestTimeoutException ||
                error is ConnectTimeoutException ||
                error is SocketTimeoutException -> true
            isPlatformIoException(error) -> true
            else -> error.cause?.let { isTransientFailure(it) } ?: false
        }
    }
}
