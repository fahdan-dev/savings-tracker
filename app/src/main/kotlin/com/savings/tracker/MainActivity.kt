package com.savings.tracker

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.navigation.SavingsApp
import com.savings.tracker.ui.format.LocalCurrency
import com.savings.tracker.ui.localization.ProvideAppLocale
import com.savings.tracker.ui.theme.SavingsTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val currency by viewModel.currency.collectAsStateWithLifecycle()
            val language by viewModel.language.collectAsStateWithLifecycle()

            ProvideAppLocale(language) {
                CompositionLocalProvider(LocalCurrency provides currency) {
                    SavingsTheme(themeMode = themeMode) {
                        SavingsApp()
                    }
                }
            }
        }
    }
}
