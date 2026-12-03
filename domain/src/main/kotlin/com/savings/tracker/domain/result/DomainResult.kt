package com.savings.tracker.domain.result

import com.savings.tracker.domain.error.DomainError

sealed interface DomainResult<out T> {
    data class Success<T>(val value: T) : DomainResult<T>
    data class Failure(val error: DomainError) : DomainResult<Nothing>

    companion object {
        fun <T> success(value: T): DomainResult<T> = Success(value)
        fun <T> failure(error: DomainError): DomainResult<T> = Failure(error)
    }
}

fun <T> DomainResult<T>.valueOrNull(): T? = (this as? DomainResult.Success)?.value

fun <T> DomainResult<T>.errorOrNull(): DomainError? = (this as? DomainResult.Failure)?.error

inline fun <T, R> DomainResult<T>.map(transform: (T) -> R): DomainResult<R> = when (this) {
    is DomainResult.Success -> DomainResult.Success(transform(value))
    is DomainResult.Failure -> this
}

inline fun <T> DomainResult<T>.onSuccess(block: (T) -> Unit): DomainResult<T> = apply {
    if (this is DomainResult.Success) block(value)
}

inline fun <T> DomainResult<T>.onFailure(block: (DomainError) -> Unit): DomainResult<T> = apply {
    if (this is DomainResult.Failure) block(error)
}
