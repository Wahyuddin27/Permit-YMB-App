package com.example.platform

import platform.Foundation.NSCalendar
import platform.Foundation.NSCalendarIdentifierGregorian
import platform.Foundation.NSCalendarUnitDay
import platform.Foundation.NSCalendarUnitMonth
import platform.Foundation.NSCalendarUnitYear
import platform.Foundation.NSDate
import platform.Foundation.NSDateFormatter
import platform.Foundation.NSLocale
import platform.Foundation.NSTimeZone
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.Foundation.timeIntervalSince1970
import platform.Foundation.timeZoneWithAbbreviation

actual fun currentTimeMillis(): Long =
    (NSDate().timeIntervalSince1970 * 1000.0).toLong()

actual fun todayUtcMillis(): Long {
    val calendar = NSCalendar(calendarIdentifier = NSCalendarIdentifierGregorian)
    val utc = NSTimeZone.timeZoneWithAbbreviation("UTC")!!
    calendar.timeZone = utc
    val now = NSDate()
    val components = calendar.components(
        unitFlags = NSCalendarUnitYear or NSCalendarUnitMonth or NSCalendarUnitDay,
        fromDate = now,
    )
    components.hour = 0
    components.minute = 0
    components.second = 0
    val midnight = calendar.dateFromComponents(components) ?: now
    return (midnight.timeIntervalSince1970 * 1000.0).toLong()
}

actual fun formatSubmissionTimestamp(epochMillis: Long): String {
    val formatter = NSDateFormatter().apply {
        dateFormat = "dd/MM/yyyy HH:mm:ss"
        locale = NSLocale("id_ID")
    }
    val date = NSDate.dateWithTimeIntervalSince1970(epochMillis.toDouble() / 1000.0)
    return formatter.stringFromDate(date)
}
