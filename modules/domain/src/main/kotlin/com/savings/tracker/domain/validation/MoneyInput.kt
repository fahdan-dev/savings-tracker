package com.savings.tracker.domain.validation

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.map

/** The caller keeps raw text. A blank field is distinct from a submitted zero. */
object MoneyInput {
    fun parse(
        raw: String,
        currency: Currency,
        language: AppLanguage,
        target: Boolean = false,
    ): DomainResult<Money?> {
        val text = raw.trim()
        if (text.isEmpty()) return DomainResult.Success(null)
        val decimal = if (language == AppLanguage.INDONESIAN) ',' else '.'
        val group = if (decimal == '.') ',' else '.'
        if (text.any { it !in '0'..'9' && it != group && it != decimal }) {
            return DomainResult.Failure(DomainError.InvalidAmount)
        }
        val whole = text.substringBefore(decimal)
        val fraction = text.substringAfter(decimal, "")
        if (decimal in text && (fraction.length !in 1..currency.precision ||
                fraction.any { it !in '0'..'9' })) {
            return DomainResult.Failure(DomainError.BadPrecision)
        }
        if (whole.isEmpty()) return DomainResult.Failure(DomainError.InvalidAmount)
        if (group in whole) {
            val groups = whole.split(group)
            if (groups.first().length !in 1..3 || whole.startsWith('0') ||
                groups.drop(1).any { it.length != 3 }) {
                return DomainResult.Failure(DomainError.BadGrouping)
            }
        }
        val digits = whole.replace(group.toString(), "").trimStart('0').ifEmpty { "0" }
        val minor = (digits + fraction.padEnd(currency.precision, '0')).toLongOrNull()
            ?: return DomainResult.Failure(DomainError.Overflow)
        val validation = if (target) GoalValidator.validateTarget(minor, currency)
        else TransactionValidator.validateAmount(minor, currency)
        return validation.map { Money(it, currency) }
    }
}
