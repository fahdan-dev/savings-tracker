package com.savings.tracker.ui.localization

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import com.savings.tracker.domain.model.AppLanguage
import java.util.Locale

/**
 * Applies the in-app language without recreating the activity, which avoids the
 * blank/black frame that AppCompat's locale switch produces on recreation.
 */
@Composable
fun ProvideAppLocale(language: AppLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val locale = remember(language) { Locale.forLanguageTag(language.tag) }
    val configuration = remember(context, locale) {
        Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
    }
    val localizedContext = remember(context, configuration) {
        context.createConfigurationContext(configuration)
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides configuration,
        content = content,
    )
}
