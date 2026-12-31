package com.savings.tracker.ui.localization

import android.annotation.SuppressLint
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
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
 *
 * The context is a [ContextWrapper] around the real Activity rather than a bare
 * `createConfigurationContext()` result: Hilt's `hiltViewModel()` walks the
 * wrapper chain and requires an Activity, and a bare `ContextImpl` makes it
 * throw "Expected an activity context".
 */
@Composable
fun ProvideAppLocale(language: AppLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val locale = remember(language) { Locale.forLanguageTag(language.tag) }
    val base = LocalConfiguration.current
    val configuration = remember(base, locale) {
        localizedConfiguration(base, locale)
    }
    val localizedContext = remember(context, configuration) {
        val localizedResources: Resources = context
            .createConfigurationContext(configuration)
            .resources
        object : ContextWrapper(context) {
            override fun getResources(): Resources = localizedResources
        }
    }
    CompositionLocalProvider(
        LocalContext provides localizedContext,
        LocalConfiguration provides configuration,
        content = content,
    )
}

// Library lint cannot inspect :app's bundle.language.enableSplit = false.
// The application always packages both translations for offline switching.
@SuppressLint("AppBundleLocaleChanges")
private fun localizedConfiguration(base: Configuration, locale: Locale) =
    Configuration(base).apply { setLocale(locale) }
