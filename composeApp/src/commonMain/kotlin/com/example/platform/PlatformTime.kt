package com.example.platform

expect fun currentTimeMillis(): Long

expect fun todayUtcMillis(): Long

expect fun formatSubmissionTimestamp(epochMillis: Long): String

fun formatUtcDate(utcMillis: Long): String {
    val millisPerDay = 86_400_000L
    val days = if (utcMillis >= 0L) {
        utcMillis / millisPerDay
    } else {
        (utcMillis - millisPerDay + 1L) / millisPerDay
    }
    val z = days + 719_468L
    val era = (if (z >= 0L) z else z - 146_096L) / 146_097L
    val doe = z - era * 146_097L
    val yoe = (doe - doe / 1_460L + doe / 36_524L - doe / 146_096L) / 365L
    val y = yoe + era * 400L
    val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
    val mp = (5L * doy + 2L) / 153L
    val d = (doy - (153L * mp + 2L) / 5L + 1L).toInt()
    val m = (mp + if (mp < 10L) 3L else -9L).toInt()
    val year = (y + if (m <= 2) 1L else 0L).toInt()
    val dayStr = d.toString().padStart(2, '0')
    val monthStr = m.toString().padStart(2, '0')
    val yearStr = year.toString().padStart(4, '0')
    return "$dayStr / $monthStr / $yearStr"
}

fun formatPercentId(value: Float): String {
    val roundedTenths = kotlin.math.round(value * 10f).toInt()
    val whole = roundedTenths / 10
    val frac = kotlin.math.abs(roundedTenths % 10)
    return if (frac == 0) "$whole%" else "$whole,$frac%"
}
