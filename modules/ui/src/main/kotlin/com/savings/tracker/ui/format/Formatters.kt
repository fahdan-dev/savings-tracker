package com.savings.tracker.ui.format

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.R
import java.math.BigDecimal
import java.math.BigInteger
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Default for a new goal or an empty dashboard only. */
val LocalCurrency = staticCompositionLocalOf { Currency.IDR }

@Composable
fun moneyText(amount: Long, currency: Currency?): String = moneyText(amount.toBigInteger(), currency)

@Composable
fun moneyText(amount: BigInteger, currency: Currency?): String {
    val locale = rememberAppLocale()
    return if (currency == null) {
        stringResource(R.string.unassigned_amount, NumberFormat.getIntegerInstance(locale).format(amount))
    } else AppFormatters.formatMoney(amount, currency, locale)
}

@Composable
fun signedMoneyText(type: TransactionType, amount: Long, currency: Currency?): String =
    (if (type == TransactionType.DEPOSIT) "+" else "−") + moneyText(amount, currency)

object AppFormatters {
    fun editable(amount: Long, currency: Currency, language: AppLanguage): String {
        val decimal = BigDecimal.valueOf(amount, currency.precision).toPlainString()
        return if (language == AppLanguage.INDONESIAN) decimal.replace('.', ',') else decimal
    }

    fun formatMoney(amount: Long, currency: Currency, locale: Locale): String =
        formatMoney(amount.toBigInteger(), currency, locale)

    fun formatMoney(amount: BigInteger, currency: Currency, locale: Locale): String {
        val numbers = NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = currency.precision
            maximumFractionDigits = currency.precision
        }
        val symbol = if (currency == Currency.IDR) "Rp " else "$"
        return symbol + numbers.format(BigDecimal(amount, currency.precision))
    }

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

    /** UTC-midnight millis for a date-only value, as expected by Material date pickers. */
    fun utcMillisForEpochDay(epochDay: Long): Long =
        LocalDate.ofEpochDay(epochDay)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()

    fun todayEpochDay(): Long = LocalDate.now().toEpochDay()

}

@Composable
fun rememberAppLocale(): Locale {
    val configuration = LocalConfiguration.current
    val locales = configuration.locales
    return remember(locales) {
        if (locales.isEmpty) Locale.getDefault() else locales[0]
    }
}
