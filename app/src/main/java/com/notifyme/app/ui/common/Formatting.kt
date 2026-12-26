package com.notifyme.app.ui.common

import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Currency
import java.util.Locale

/** Pure formatting helpers (no Android dependencies) so they can be unit tested. */

fun formatDate(date: LocalDate, locale: Locale): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

fun formatTime(time: LocalTime, locale: Locale): String =
    time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))

/** Amount stored in minor units, shown with the currency's own number of decimals. */
fun formatMoney(minorUnits: Long, currencyCode: String, locale: Locale): String {
    val digits = runCatching { Currency.getInstance(currencyCode).defaultFractionDigits }
        .getOrDefault(2).coerceAtLeast(0)
    val format = NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = digits
        maximumFractionDigits = digits
    }
    return "${format.format(BigDecimal.valueOf(minorUnits, digits))} $currencyCode"
}

enum class OffsetUnit { AT_DUE, DAYS, HOURS, MINUTES }

/** Describes an advance-alert offset with the largest unit that divides it exactly. */
fun describeOffset(offsetMinutes: Int): Pair<OffsetUnit, Int> = when {
    offsetMinutes <= 0 -> OffsetUnit.AT_DUE to 0
    offsetMinutes % (24 * 60) == 0 -> OffsetUnit.DAYS to offsetMinutes / (24 * 60)
    offsetMinutes % 60 == 0 -> OffsetUnit.HOURS to offsetMinutes / 60
    else -> OffsetUnit.MINUTES to offsetMinutes
}
