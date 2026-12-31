package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.result.DomainResult
import kotlinx.coroutines.CancellationException

/** Reads performed before an atomic write may fail independently of validation. */
internal inline fun <T> withStorageErrors(block: () -> DomainResult<T>): DomainResult<T> = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    DomainResult.Failure(DomainError.StorageFailure)
}
