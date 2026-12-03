package com.savings.tracker.di

import android.content.Context
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.repository.SavingsRepositoryImpl
import com.savings.tracker.data.settings.SettingsRepositoryImpl
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.repository.SettingsRepository
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.time.SystemTimeProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SavingsDatabase =
        SavingsDatabase.create(context)

    @Provides
    @Singleton
    fun provideSavingsRepository(database: SavingsDatabase): SavingsRepository =
        SavingsRepositoryImpl(
            database = database,
            goalDao = database.savingsGoalDao(),
            transactionDao = database.transactionDao(),
        )

    @Provides
    @Singleton
    fun provideSettingsRepository(@ApplicationContext context: Context): SettingsRepository =
        SettingsRepositoryImpl(context)

    @Provides
    @Singleton
    fun provideTimeProvider(): TimeProvider = SystemTimeProvider()
}
