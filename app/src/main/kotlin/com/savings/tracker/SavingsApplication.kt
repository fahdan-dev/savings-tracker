package com.savings.tracker

import android.app.Application
import android.util.Log
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.savings.tracker.domain.usecase.VerifyLedgerUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class SavingsApplication : Application() {

    @Inject
    lateinit var verifyLedger: VerifyLedgerUseCase

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        applyDefaultLocale()

        if (BuildConfig.DEBUG) {
            applicationScope.launch {
                runCatching { verifyLedger() }
                    .onSuccess { mismatches ->
                        if (mismatches.isEmpty()) {
                            Log.d(TAG, "Debug ledger verification passed")
                        } else {
                            mismatches.forEach { mismatch ->
                                Log.e(
                                    TAG,
                                    "LEDGER DRIFT goal=${mismatch.goalName} (${mismatch.goalId}) " +
                                        "cached=${mismatch.cachedAmount} " +
                                        "ledger=${mismatch.ledgerAmount}",
                                )
                            }
                        }
                    }
                    .onFailure { error ->
                        Log.e(TAG, "Debug ledger verification failed", error)
                    }
            }
        }
    }

    private fun applyDefaultLocale() {
        if (AppCompatDelegate.getApplicationLocales().isEmpty) {
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(DEFAULT_LANGUAGE),
            )
        }
    }

    private companion object {
        const val TAG = "SavingsTracker"
        const val DEFAULT_LANGUAGE = "id"
    }
}
