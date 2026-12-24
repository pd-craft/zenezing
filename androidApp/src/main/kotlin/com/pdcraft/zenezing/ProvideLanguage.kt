package com.pdcraft.zenezing

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.pdcraft.zenezing.domain.settings.AppLanguage
import java.util.Locale

/**
 * Shows [content]'s texts in [language] and switches them live, without a new Activity. The Compose resources (1.13.0) pick their file by
 * the process's default locale, which no composition observes, and read [LocalConfiguration], whose change makes every text read again:
 * so both change here. [LocalContext] stays the Activity: a fold is not reported to a wrapped one on older devices (androidx.window 1.5.0).
 */
@Composable
internal fun ProvideLanguage(language: AppLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val own = LocalConfiguration.current
    val configuration = remember(own, language) { own.inLanguage(language) }
    // Material's own texts (screen reader labels).
    val resources = remember(context, configuration) { context.createConfigurationContext(configuration).resources }
    val locale = configuration.locales[0]
    // In the composition, so that the content below already reads it, in the first frame too. A composition thrown away does no harm: the
    // value comes from the parameters alone, and the next one sets it again.
    Locale.setDefault(locale)
    // Android puts the phone's locale back at each configuration change of the process, also at one behind a closed screen that ends where
    // it began (dark mode on and off again), which recomposes nothing.
    LifecycleResumeEffect(locale) {
        Locale.setDefault(locale)
        onPauseOrDispose {}
    }
    CompositionLocalProvider(LocalConfiguration provides configuration, LocalResources provides resources, content = content)
}

/** This configuration in [language]; itself for [AppLanguage.System]. */
internal fun Configuration.inLanguage(language: AppLanguage): Configuration {
    val locale =
        when (language) {
            AppLanguage.System -> return this
            AppLanguage.Hungarian -> Locale.forLanguageTag("hu")
            AppLanguage.English -> Locale.ENGLISH
        }
    return Configuration(this).apply { setLocale(locale) }
}
