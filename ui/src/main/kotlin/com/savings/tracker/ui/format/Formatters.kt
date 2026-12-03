package com.savings.tracker.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.TransactionType
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The currency selected in Settings. Falls back to IDR until the preference loads. */
val LocalCurrency = staticCompositionLocalOf { Currency.IDR }

@Composable
fun moneyText(amount: Long): String {
    val currency = LocalCurrency.current
    return AppFormatters.formatMoney(amount, currency, rememberAppLocale())
}

@Composable
fun signedMoneyText(type: TransactionType, amount: Long): String {
    val currency = LocalCurrency.current
    return AppFormatters.signedAmount(type, amount, currency, rememberAppLocale())
}

object AppFormatters {
    fun formatGrouped(digits: String, locale: Locale): String {
        if (digits.isEmpty()) return ""
        val value = digits.toLongOrNull() ?: return digits
        return NumberFormat.getIntegerInstance(locale).format(value)
    }

    fun formatMoney(amount: Long, currency: Currency, locale: Locale): String = when (currency) {
        Currency.IDR -> "Rp " + NumberFormat.getIntegerInstance(locale).format(amount)
        Currency.USD -> NumberFormat.getCurrencyInstance(Locale.US).format(amount)
    }

    fun signedAmount(
        type: TransactionType,
        amount: Long,
        currency: Currency,
        locale: Locale,
    ): String =
        (if (type == TransactionType.DEPOSIT) "+" else "−") + formatMoney(amount, currency, locale)

    fun formatEpochDay(epochDay: Long, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(locale)
            .format(LocalDate.ofEpochDay(epochDay))

    fun formatLocalDate(date: LocalDate, locale: Locale): String =
        DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            .withLocale(locale)
            .format(date)

    fun formatMillis(millis: Long, locale: Locale): String =
        formatLocalDate(localDate(millis), locale)

    fun localDate(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    fun epochDayFromUtcMillis(utcMillis: Long): Long =
        Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()

    fun millisAtStartOfLocalDay(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay)
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

    /** UTC-midnight millis for a date-only value, as expected by Material date pickers. */
    fun utcMillisForEpochDay(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

    /** Keeps digits only, drops leading zeroes, and caps the length at 12 digits. */
    fun digitsOnly(raw: String): String {
        val digits = raw.filter(Char::isDigit).take(12)
        if (digits.isEmpty()) return ""
        val withoutLeadingZeroes = digits.trimStart('0')
        return withoutLeadingZeroes.ifEmpty { "0" }
    }

    fun parseAmount(digits: String): Long? = digits.toLongOrNull()
}

@Composable
fun rememberAppLocale(): Locale {
    val configuration = LocalConfiguration.current
    val locales = configuration.locales
    return remember(locales) {
        if (locales.isEmpty) Locale.getDefault() else locales[0]
    }
}
