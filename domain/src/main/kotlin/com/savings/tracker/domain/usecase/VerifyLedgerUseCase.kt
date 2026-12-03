package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.repository.SavingsRepository
import javax.inject.Inject

class VerifyLedgerUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    suspend operator fun invoke(): List<LedgerMismatch> = repository.verifyLedger()
}
