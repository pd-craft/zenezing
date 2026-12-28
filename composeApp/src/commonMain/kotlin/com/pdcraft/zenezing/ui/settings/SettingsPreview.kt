package com.pdcraft.zenezing.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.atHeadroom
import kotlinx.coroutines.Dispatchers

private val PREVIEW_APP_INFO = AppInfo(appName = "ZENEZING Preview Name", versionName = "0.1.0", versionCode = 1)
private val PREVIEW_SETTINGS = Settings(ThemeMode.Dark, minVelocity = 20, maxVelocity = 110)
private val PREVIEW_STAGE_IMAGES = listOf(StageBackground.PaintedVillage, StageBackground.MoonlitCabin)

@Preview
@Composable
private fun SettingsDarkPreview() {
    AppTheme(themeMode = ThemeMode.Dark) {
        SettingsContent(
            settings = PREVIEW_SETTINGS,
            onTheme = {},
            onLanguage = {},
            onShowFxTabs = {},
            onShowPro = {},
            onShowNoteLabels = {},
            onVelocityRange = { _, _ -> },
            onLayerStarts = { _, _ -> },
            onPreviewVelocity = {},
            onGestureSpan = {},
            onSlideEffect = {},
            onPadShape = {},
            onFormInMs = {},
            onFormOutMs = {},
            onFormHits = {},
            onSparkles = {},
            onFullScreenSnow = {},
            onSnowMode = {},
            stageImages = PREVIEW_STAGE_IMAGES,
            onStageBackground = {},
            onAnimationRate = {},
            resetCurrentShown = true,
            onResetCurrent = {},
            resetAllShown = true,
            onResetAll = {},
            onFactoryReset = {},
            onCpuReadout = {},
            stateFile = StateFileActions(onExport = {}, onImport = {}),
            onHelp = {},
            onAbout = {},
            onDone = {},
            uiLog = null,
        )
    }
}

@Preview
@Composable
private fun SettingsLightPreview() {
    AppTheme(themeMode = ThemeMode.Light) {
        SettingsContent(
            settings = Settings(ThemeMode.Light, minVelocity = 80, maxVelocity = 80),
            onTheme = {},
            onLanguage = {},
            onShowFxTabs = {},
            onShowPro = {},
            onShowNoteLabels = {},
            onVelocityRange = { _, _ -> },
            onLayerStarts = { _, _ -> },
            onPreviewVelocity = {},
            onGestureSpan = {},
            onSlideEffect = {},
            onPadShape = {},
            onFormInMs = {},
            onFormOutMs = {},
            onFormHits = {},
            onSparkles = {},
            onFullScreenSnow = {},
            onSnowMode = {},
            stageImages = PREVIEW_STAGE_IMAGES,
            onStageBackground = {},
            onAnimationRate = {},
            resetCurrentShown = false,
            onResetCurrent = {},
            resetAllShown = true,
            onResetAll = {},
            onFactoryReset = {},
            onCpuReadout = {},
            stateFile = StateFileActions(onExport = {}, onImport = {}),
            onHelp = {},
            onAbout = {},
            onDone = {},
            uiLog = null,
        )
    }
}

@Preview
@Suppress("InjectDispatcher") // A preview reads the licence text at once, on the thread that composes it.
@Composable
private fun AboutLightPreview() {
    AppTheme(themeMode = ThemeMode.Light) {
        AboutScreen(appInfo = PREVIEW_APP_INFO, onBack = {}, uiLog = null, loader = Dispatchers.Unconfined)
    }
}

/** Settings with every string at headroom length: no text may be cut. */
@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun SettingsHeadroomPreview() {
    AppTheme(themeMode = ThemeMode.Dark) {
        SettingsContent(
            settings = PREVIEW_SETTINGS,
            onTheme = {},
            onLanguage = {},
            onShowFxTabs = {},
            onShowPro = {},
            onShowNoteLabels = {},
            onVelocityRange = { _, _ -> },
            onLayerStarts = { _, _ -> },
            onPreviewVelocity = {},
            onGestureSpan = {},
            onSlideEffect = {},
            onPadShape = {},
            onFormInMs = {},
            onFormOutMs = {},
            onFormHits = {},
            onSparkles = {},
            onFullScreenSnow = {},
            onSnowMode = {},
            stageImages = PREVIEW_STAGE_IMAGES,
            onStageBackground = {},
            onAnimationRate = {},
            resetCurrentShown = false,
            onResetCurrent = {},
            resetAllShown = true,
            onResetAll = {},
            onFactoryReset = {},
            onCpuReadout = {},
            stateFile = StateFileActions(onExport = {}, onImport = {}),
            onHelp = {},
            onAbout = {},
            onDone = {},
            uiLog = null,
            shown = ::atHeadroom,
        )
    }
}

/** Christmas Settings (its festive rows and the Stage background row) with every string at headroom length: no text may be cut. */
@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun SettingsChristmasHeadroomPreview() {
    AppTheme(themeMode = ThemeMode.Christmas) {
        SettingsContent(
            settings = Settings(ThemeMode.Christmas, stageBackground = StageBackground.MoonlitCabin),
            onTheme = {},
            onLanguage = {},
            onShowFxTabs = {},
            onShowPro = {},
            onShowNoteLabels = {},
            onVelocityRange = { _, _ -> },
            onLayerStarts = { _, _ -> },
            onPreviewVelocity = {},
            onGestureSpan = {},
            onSlideEffect = {},
            onPadShape = {},
            onFormInMs = {},
            onFormOutMs = {},
            onFormHits = {},
            onSparkles = {},
            onFullScreenSnow = {},
            onSnowMode = {},
            stageImages = PREVIEW_STAGE_IMAGES,
            onStageBackground = {},
            onAnimationRate = {},
            resetCurrentShown = false,
            onResetCurrent = {},
            resetAllShown = true,
            onResetAll = {},
            onFactoryReset = {},
            onCpuReadout = {},
            stateFile = null,
            onHelp = {},
            onAbout = {},
            onDone = {},
            uiLog = null,
            shown = ::atHeadroom,
        )
    }
}

/** About with every string at headroom length: no text may be cut. */
@Preview(widthDp = 360, heightDp = 640)
@Suppress("InjectDispatcher") // A preview reads the licence text at once, on the thread that composes it.
@Composable
private fun AboutHeadroomPreview() {
    AppTheme(themeMode = ThemeMode.Light) {
        AboutScreen(appInfo = PREVIEW_APP_INFO, onBack = {}, uiLog = null, loader = Dispatchers.Unconfined, shown = ::atHeadroom)
    }
}
