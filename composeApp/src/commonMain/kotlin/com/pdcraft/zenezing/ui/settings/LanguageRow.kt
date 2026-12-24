package com.pdcraft.zenezing.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.settings.AppLanguage
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.settings_language_english
import com.pdcraft.zenezing.ui.resources.settings_language_hungarian
import com.pdcraft.zenezing.ui.resources.settings_language_label
import com.pdcraft.zenezing.ui.resources.settings_language_system
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The language row under the theme: the phone's language, or one the player chose ([AppLanguage]). */
@Composable
internal fun LanguageRow(
    language: AppLanguage,
    onLanguage: (AppLanguage) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val languages = AppLanguage.entries
    SegmentedRow(
        label = shown(stringResource(Res.string.settings_language_label)),
        items = languages.map { shown(stringResource(languageName(it))) },
        selected = language.ordinal,
        onSelect = { onLanguage(languages[it]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsLanguage"),
    )
}

private fun languageName(language: AppLanguage): StringResource =
    when (language) {
        AppLanguage.System -> Res.string.settings_language_system
        AppLanguage.Hungarian -> Res.string.settings_language_hungarian
        AppLanguage.English -> Res.string.settings_language_english
    }
