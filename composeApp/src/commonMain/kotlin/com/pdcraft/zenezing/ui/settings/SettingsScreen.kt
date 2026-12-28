package com.pdcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.SnowMode
import com.pdcraft.zenezing.domain.festive.StageBackground
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.AppLanguage
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.HitStrength
import com.pdcraft.zenezing.services.state.api.Action
import com.pdcraft.zenezing.services.state.api.ActionSource
import com.pdcraft.zenezing.services.state.api.Back
import com.pdcraft.zenezing.services.state.api.Layer
import com.pdcraft.zenezing.services.state.api.OpenLayer
import com.pdcraft.zenezing.services.state.api.ResetAllPresets
import com.pdcraft.zenezing.services.state.api.ResetPreset
import com.pdcraft.zenezing.services.state.api.ResetToFactory
import com.pdcraft.zenezing.services.state.api.SetAnimationRate
import com.pdcraft.zenezing.services.state.api.SetCpuReadout
import com.pdcraft.zenezing.services.state.api.SetFormHits
import com.pdcraft.zenezing.services.state.api.SetFormInMs
import com.pdcraft.zenezing.services.state.api.SetFormOutMs
import com.pdcraft.zenezing.services.state.api.SetFullScreenSnow
import com.pdcraft.zenezing.services.state.api.SetGestureSpan
import com.pdcraft.zenezing.services.state.api.SetLanguage
import com.pdcraft.zenezing.services.state.api.SetLayerStarts
import com.pdcraft.zenezing.services.state.api.SetPadShape
import com.pdcraft.zenezing.services.state.api.SetShowFxTabs
import com.pdcraft.zenezing.services.state.api.SetShowNoteLabels
import com.pdcraft.zenezing.services.state.api.SetShowPro
import com.pdcraft.zenezing.services.state.api.SetSlideEffect
import com.pdcraft.zenezing.services.state.api.SetSnowMode
import com.pdcraft.zenezing.services.state.api.SetSparkles
import com.pdcraft.zenezing.services.state.api.SetStageBackground
import com.pdcraft.zenezing.services.state.api.SetTheme
import com.pdcraft.zenezing.services.state.api.SetVelocityRange
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.canResetAllSounds
import com.pdcraft.zenezing.services.state.api.canResetPlayingSound
import com.pdcraft.zenezing.ui.components.ConfirmDialog
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.NavRow
import com.pdcraft.zenezing.ui.components.Page
import com.pdcraft.zenezing.ui.components.RangeSliderRow
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.components.ToggleRow
import com.pdcraft.zenezing.ui.components.stepIndexAt
import com.pdcraft.zenezing.ui.components.stepPosition
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_cancel
import com.pdcraft.zenezing.ui.resources.common_done
import com.pdcraft.zenezing.ui.resources.common_off
import com.pdcraft.zenezing.ui.resources.common_on
import com.pdcraft.zenezing.ui.resources.common_reset
import com.pdcraft.zenezing.ui.resources.help_title
import com.pdcraft.zenezing.ui.resources.pad_layout_note_names
import com.pdcraft.zenezing.ui.resources.settings_about_caption
import com.pdcraft.zenezing.ui.resources.settings_about_label
import com.pdcraft.zenezing.ui.resources.settings_factory_reset_label
import com.pdcraft.zenezing.ui.resources.settings_factory_reset_text
import com.pdcraft.zenezing.ui.resources.settings_factory_reset_title
import com.pdcraft.zenezing.ui.resources.settings_full_screen_snow_hint
import com.pdcraft.zenezing.ui.resources.settings_full_screen_snow_label
import com.pdcraft.zenezing.ui.resources.settings_gesture_span_extra_long
import com.pdcraft.zenezing.ui.resources.settings_gesture_span_label
import com.pdcraft.zenezing.ui.resources.settings_gesture_span_long
import com.pdcraft.zenezing.ui.resources.settings_gesture_span_medium
import com.pdcraft.zenezing.ui.resources.settings_gesture_span_short
import com.pdcraft.zenezing.ui.resources.settings_help_caption
import com.pdcraft.zenezing.ui.resources.settings_layers_hint
import com.pdcraft.zenezing.ui.resources.settings_layers_label
import com.pdcraft.zenezing.ui.resources.settings_layers_loud_desc
import com.pdcraft.zenezing.ui.resources.settings_layers_medium_desc
import com.pdcraft.zenezing.ui.resources.settings_layers_value
import com.pdcraft.zenezing.ui.resources.settings_reset_all_label
import com.pdcraft.zenezing.ui.resources.settings_reset_all_text
import com.pdcraft.zenezing.ui.resources.settings_reset_all_title
import com.pdcraft.zenezing.ui.resources.settings_reset_current_label
import com.pdcraft.zenezing.ui.resources.settings_reset_current_text
import com.pdcraft.zenezing.ui.resources.settings_reset_current_title
import com.pdcraft.zenezing.ui.resources.settings_show_fx_tabs_label
import com.pdcraft.zenezing.ui.resources.settings_show_pro_label
import com.pdcraft.zenezing.ui.resources.settings_slide_effect_crosshair
import com.pdcraft.zenezing.ui.resources.settings_slide_effect_label
import com.pdcraft.zenezing.ui.resources.settings_slide_effect_magic_trail
import com.pdcraft.zenezing.ui.resources.settings_slide_effect_off
import com.pdcraft.zenezing.ui.resources.settings_stage_background_drawn
import com.pdcraft.zenezing.ui.resources.settings_stage_background_label
import com.pdcraft.zenezing.ui.resources.settings_stage_background_moonlit_cabin
import com.pdcraft.zenezing.ui.resources.settings_stage_background_painted_village
import com.pdcraft.zenezing.ui.resources.settings_theme_christmas
import com.pdcraft.zenezing.ui.resources.settings_theme_dark
import com.pdcraft.zenezing.ui.resources.settings_theme_label
import com.pdcraft.zenezing.ui.resources.settings_theme_light
import com.pdcraft.zenezing.ui.resources.settings_title
import com.pdcraft.zenezing.ui.resources.settings_velocity_fixed_value
import com.pdcraft.zenezing.ui.resources.settings_velocity_hint
import com.pdcraft.zenezing.ui.resources.settings_velocity_label
import com.pdcraft.zenezing.ui.resources.settings_velocity_max_bound
import com.pdcraft.zenezing.ui.resources.settings_velocity_max_desc
import com.pdcraft.zenezing.ui.resources.settings_velocity_min_bound
import com.pdcraft.zenezing.ui.resources.settings_velocity_min_desc
import com.pdcraft.zenezing.ui.resources.settings_velocity_range_value
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// The layer starts' thumbs stay a strength apart: the medium layer keeps at least one (Settings.clampLoudFrom).
private const val LAYER_GAP = 1

/**
 * Settings screen root: reads the settings slice from [state], passes values down, and turns callbacks into store actions;
 * [onPreviewNote] plays a velocity preview at a hit strength. [stateFile] (debug and measure builds; null in release) shows the
 * developer block at the page's bottom. [stageImages] are the owner's Stage images this build carries (empty: no Stage background row).
 */
@Suppress("LongParameterList") // The screen root's store and platform hooks.
@Composable
fun SettingsScreen(
    state: State,
    dispatch: (Action) -> Unit,
    onPreviewNote: (strength: Int) -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    stateFile: StateFileActions? = null,
    stageImages: List<StageBackground> = emptyList(),
) {
    val sounds = state.presets.sounds
    SettingsContent(
        settings = state.settings,
        onTheme = { dispatch(SetTheme(it, ActionSource.User)) },
        onLanguage = { dispatch(SetLanguage(it, ActionSource.User)) },
        onShowFxTabs = { dispatch(SetShowFxTabs(it, ActionSource.User)) },
        onShowPro = { dispatch(SetShowPro(it, ActionSource.User)) },
        onShowNoteLabels = { dispatch(SetShowNoteLabels(it, ActionSource.User)) },
        onVelocityRange = { min, max -> dispatch(SetVelocityRange(min, max, ActionSource.User)) },
        onLayerStarts = { medium, loud -> dispatch(SetLayerStarts(medium, loud, ActionSource.User)) },
        onPreviewVelocity = onPreviewNote,
        onGestureSpan = { dispatch(SetGestureSpan(it, ActionSource.User)) },
        onSlideEffect = { dispatch(SetSlideEffect(it, ActionSource.User)) },
        onPadShape = { dispatch(SetPadShape(it, ActionSource.User)) },
        onFormInMs = { dispatch(SetFormInMs(it, ActionSource.User)) },
        onFormOutMs = { dispatch(SetFormOutMs(it, ActionSource.User)) },
        onFormHits = { dispatch(SetFormHits(it, ActionSource.User)) },
        onSparkles = { dispatch(SetSparkles(it, ActionSource.User)) },
        onFullScreenSnow = { dispatch(SetFullScreenSnow(it, ActionSource.User)) },
        onSnowMode = { dispatch(SetSnowMode(it, ActionSource.User)) },
        stageImages = stageImages,
        onStageBackground = { dispatch(SetStageBackground(it, ActionSource.User)) },
        onAnimationRate = { dispatch(SetAnimationRate(it, ActionSource.User)) },
        resetCurrentShown = canResetPlayingSound(state),
        onResetCurrent = { if (sounds is Sounds.Loaded) dispatch(ResetPreset(sounds.library.activeId, ActionSource.User)) },
        resetAllShown = canResetAllSounds(state),
        onResetAll = { dispatch(ResetAllPresets(ActionSource.User)) },
        onFactoryReset = { dispatch(ResetToFactory(ActionSource.User)) },
        onCpuReadout = { dispatch(SetCpuReadout(it, ActionSource.User)) },
        stateFile = stateFile,
        onHelp = { dispatch(OpenLayer(Layer.Help, ActionSource.User)) },
        onAbout = { dispatch(OpenLayer(Layer.About, ActionSource.User)) },
        onDone = { dispatch(Back(ActionSource.User)) },
        uiLog = uiLog,
        modifier = modifier,
    )
}

// Internal stateless content composable for SettingsScreen and previews: a column of rows, some shown by a condition.
@Suppress("LongParameterList", "LongMethod", "CyclomaticComplexMethod")
@Composable
internal fun SettingsContent(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onLanguage: (AppLanguage) -> Unit,
    onShowFxTabs: (Boolean) -> Unit,
    onShowPro: (Boolean) -> Unit,
    onShowNoteLabels: (Boolean) -> Unit,
    onVelocityRange: (min: Int, max: Int) -> Unit,
    onLayerStarts: (mediumFrom: Int, loudFrom: Int) -> Unit,
    onPreviewVelocity: (strength: Int) -> Unit,
    onGestureSpan: (GestureSpan) -> Unit,
    onSlideEffect: (SlideEffect) -> Unit,
    onPadShape: (PadShapeMode) -> Unit,
    onFormInMs: (Int) -> Unit,
    onFormOutMs: (Int) -> Unit,
    onFormHits: (Int) -> Unit,
    onSparkles: (Boolean) -> Unit,
    onFullScreenSnow: (Boolean) -> Unit,
    onSnowMode: (SnowMode) -> Unit,
    // Empty hides the Stage background row (a build without the owner's images).
    stageImages: List<StageBackground>,
    onStageBackground: (StageBackground) -> Unit,
    onAnimationRate: (AnimationRate) -> Unit,
    // False hides the Reset current row and its confirm (no factory Sound is playing).
    resetCurrentShown: Boolean,
    onResetCurrent: () -> Unit,
    resetAllShown: Boolean,
    onResetAll: () -> Unit,
    onFactoryReset: () -> Unit,
    onCpuReadout: (Boolean) -> Unit,
    // Developer mode, the debug and measure builds: shows the developer block at the page's bottom; null in release hides it.
    stateFile: StateFileActions?,
    onHelp: () -> Unit,
    onAbout: () -> Unit,
    onDone: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    var pendingReset by rememberSaveable { mutableStateOf<PendingReset?>(null) }
    val themes = ThemeMode.entries
    val velocityValueText =
        if (settings.minVelocity == settings.maxVelocity) {
            shown(stringResource(Res.string.settings_velocity_fixed_value, settings.minVelocity.toString()))
        } else {
            shown(
                stringResource(Res.string.settings_velocity_range_value, settings.minVelocity.toString(), settings.maxVelocity.toString()),
            )
        }
    Page(
        title = shown(stringResource(Res.string.settings_title)),
        actionText = shown(stringResource(Res.string.common_done)),
        onAction = onDone,
        modifier = modifier,
        actionModifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsDone"),
    ) {
        val pending = pendingReset
        if (pending == PendingReset.Current && resetCurrentShown) {
            ConfirmDialog(
                title = shown(stringResource(Res.string.settings_reset_current_title)),
                text = shown(stringResource(Res.string.settings_reset_current_text)),
                confirmText = shown(stringResource(Res.string.common_reset)),
                cancelText = shown(stringResource(Res.string.common_cancel)),
                onConfirm = {
                    pendingReset = null
                    onResetCurrent()
                },
                onDismiss = { pendingReset = null },
                confirmModifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsResetConfirm"),
            )
        } else if (pending == PendingReset.All && resetAllShown) {
            ConfirmDialog(
                title = shown(stringResource(Res.string.settings_reset_all_title)),
                text = shown(stringResource(Res.string.settings_reset_all_text)),
                confirmText = shown(stringResource(Res.string.common_reset)),
                cancelText = shown(stringResource(Res.string.common_cancel)),
                onConfirm = {
                    pendingReset = null
                    onResetAll()
                },
                onDismiss = { pendingReset = null },
                confirmModifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsResetConfirm"),
            )
        } else if (pending == PendingReset.Factory) {
            ConfirmDialog(
                title = shown(stringResource(Res.string.settings_factory_reset_title)),
                text = shown(stringResource(Res.string.settings_factory_reset_text)),
                confirmText = shown(stringResource(Res.string.common_reset)),
                cancelText = shown(stringResource(Res.string.common_cancel)),
                onConfirm = {
                    pendingReset = null
                    onFactoryReset()
                },
                onDismiss = { pendingReset = null },
                confirmModifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsResetConfirm"),
            )
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())) {
            SegmentedRow(
                label = shown(stringResource(Res.string.settings_theme_label)),
                items = themes.map { shown(stringResource(themeName(it))) },
                selected = settings.theme.ordinal,
                onSelect = { onTheme(themes[it]) },
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsTheme"),
            )
            Divider()
            LanguageRow(settings.language, onLanguage, uiLog, shown)
            Divider()
            // Only where the theme has a Stage: the snow is the Stage's festive effect (the Stage scene's area or the whole window).
            if (AppTheme.values.stage != null) {
                OnOffRow(
                    Res.string.settings_full_screen_snow_label,
                    settings.fullScreenSnow,
                    onFullScreenSnow,
                    uiLog,
                    "settingsFullScreenSnow",
                    shown,
                    hint = shown(stringResource(Res.string.settings_full_screen_snow_hint)),
                )
                Divider()
                SnowModeRow(settings.snowMode, onSnowMode, uiLog, shown)
                Divider()
                if (stageImages.isNotEmpty()) {
                    StageBackgroundRow(settings.stageBackground, stageImages, onStageBackground, uiLog, shown)
                    Divider()
                }
            }
            OnOffRow(Res.string.settings_show_fx_tabs_label, settings.showFxTabs, onShowFxTabs, uiLog, "settingsShowFxTabs", shown)
            Divider()
            OnOffRow(Res.string.settings_show_pro_label, settings.showPro, onShowPro, uiLog, "settingsShowPro", shown)
            Divider()
            // The same setting as the pad layout picker's switch, so it is found without opening the picker (owner 2026-12-17).
            OnOffRow(Res.string.pad_layout_note_names, settings.showNoteLabels, onShowNoteLabels, uiLog, "settingsNoteNames", shown)
            Divider()
            RangeSliderRow(
                label = shown(stringResource(Res.string.settings_velocity_label)),
                hint = shown(stringResource(Res.string.settings_velocity_hint)),
                valueText = velocityValueText,
                minBoundText = shown(stringResource(Res.string.settings_velocity_min_bound)),
                maxBoundText = shown(stringResource(Res.string.settings_velocity_max_bound)),
                startDescription = stringResource(Res.string.settings_velocity_min_desc),
                endDescription = stringResource(Res.string.settings_velocity_max_desc),
                minValue = settings.minVelocity,
                maxValue = settings.maxVelocity,
                minBound = HitStrength.MIN,
                maxBound = HitStrength.MAX,
                minUpperBound = Settings.MIN_MAX_VELOCITY,
                onRangeChange = onVelocityRange,
                onReleasePreview = onPreviewVelocity,
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsVelocity"),
            )
            Divider()
            LayerStartsRow(settings, onLayerStarts, onPreviewVelocity, uiLog, shown)
            Divider()
            GestureSpanRow(settings.gestureSpan, onGestureSpan, uiLog, shown)
            Divider()
            AnimationRateRow(
                settings.animationRate,
                onAnimationRate,
                shown,
                Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsAnimationRate"),
            )
            Divider()
            if (resetCurrentShown) {
                ActionRow(
                    text = shown(stringResource(Res.string.settings_reset_current_label)),
                    onClick = { pendingReset = PendingReset.Current },
                    modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsResetCurrent"),
                )
                Divider()
            }
            if (resetAllShown) {
                ActionRow(
                    text = shown(stringResource(Res.string.settings_reset_all_label)),
                    onClick = { pendingReset = PendingReset.All },
                    modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsResetAll"),
                )
                Divider()
            }
            ActionRow(
                text = shown(stringResource(Res.string.settings_factory_reset_label)),
                onClick = { pendingReset = PendingReset.Factory },
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsFactoryReset"),
            )
            Divider()
            NavRow(
                label = shown(stringResource(Res.string.help_title)),
                caption = shown(stringResource(Res.string.settings_help_caption)),
                onClick = onHelp,
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsHelp"),
            )
            Divider()
            NavRow(
                label = shown(stringResource(Res.string.settings_about_label)),
                caption = shown(stringResource(Res.string.settings_about_caption)),
                onClick = onAbout,
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsAbout"),
            )
            if (stateFile != null) {
                DeveloperRows(
                    settings = settings,
                    onPadShape = onPadShape,
                    onFormInMs = onFormInMs,
                    onFormOutMs = onFormOutMs,
                    onFormHits = onFormHits,
                    onSparkles = onSparkles,
                    onSlideEffect = onSlideEffect,
                    onCpuReadout = onCpuReadout,
                    stateFile = stateFile,
                    uiLog = uiLog,
                    shown = shown,
                )
            }
        }
    }
}

@Composable
@Suppress("LongParameterList") // The row's value, callback and log target, and the preview's text hook.
internal fun OnOffRow(
    label: StringResource,
    on: Boolean,
    onChange: (Boolean) -> Unit,
    uiLog: UiLog?,
    uiName: String,
    shown: (String) -> String,
    hint: String? = null,
) {
    ToggleRow(
        label = shown(stringResource(label)),
        stateText = shown(stringResource(if (on) Res.string.common_on else Res.string.common_off)),
        checked = on,
        onCheckedChange = onChange,
        hint = hint,
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), uiName),
    )
}

@Composable
private fun GestureSpanRow(span: GestureSpan, onGestureSpan: (GestureSpan) -> Unit, uiLog: UiLog?, shown: (String) -> String) {
    val name =
        when (span) {
            GestureSpan.Short -> Res.string.settings_gesture_span_short
            GestureSpan.Medium -> Res.string.settings_gesture_span_medium
            GestureSpan.Long -> Res.string.settings_gesture_span_long
            GestureSpan.ExtraLong -> Res.string.settings_gesture_span_extra_long
        }
    val spans = GestureSpan.entries
    SliderRow(
        label = shown(stringResource(Res.string.settings_gesture_span_label)),
        valueText = shown(stringResource(name)),
        position = stepPosition(span.ordinal, spans.size),
        onPositionChange = { onGestureSpan(spans[stepIndexAt(it, spans.size)]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsGestureSpan"),
        steps = spans.size,
    )
}

@Composable
internal fun SlideEffectRow(effect: SlideEffect, onSlideEffect: (SlideEffect) -> Unit, uiLog: UiLog?, shown: (String) -> String) {
    val effects = SlideEffect.entries
    SegmentedRow(
        label = shown(stringResource(Res.string.settings_slide_effect_label)),
        items = effects.map { shown(stringResource(slideEffectName(it))) },
        selected = effect.ordinal,
        onSelect = { onSlideEffect(effects[it]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsSlideEffect"),
    )
}

// Drawn, then the images this build carries; a saved image the build lacks shows as Drawn, as the Stage draws it.
@Composable
private fun StageBackgroundRow(
    background: StageBackground,
    images: List<StageBackground>,
    onStageBackground: (StageBackground) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val choices = listOf(StageBackground.Drawn) + images
    SegmentedRow(
        label = shown(stringResource(Res.string.settings_stage_background_label)),
        items = choices.map { shown(stringResource(stageBackgroundName(it))) },
        selected = choices.indexOf(background).coerceAtLeast(0),
        onSelect = { onStageBackground(choices[it]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsStageBackground"),
    )
}

private fun themeName(theme: ThemeMode): StringResource =
    when (theme) {
        ThemeMode.Dark -> Res.string.settings_theme_dark
        ThemeMode.Light -> Res.string.settings_theme_light
        ThemeMode.Christmas -> Res.string.settings_theme_christmas
    }

private fun slideEffectName(effect: SlideEffect): StringResource =
    when (effect) {
        SlideEffect.Off -> Res.string.settings_slide_effect_off
        SlideEffect.Crosshair -> Res.string.settings_slide_effect_crosshair
        SlideEffect.MagicTrail -> Res.string.settings_slide_effect_magic_trail
    }

private fun stageBackgroundName(background: StageBackground): StringResource =
    when (background) {
        StageBackground.Drawn -> Res.string.settings_stage_background_drawn
        StageBackground.PaintedVillage -> Res.string.settings_stage_background_painted_village
        StageBackground.MoonlitCabin -> Res.string.settings_stage_background_moonlit_cabin
    }

/** Which Reset confirm is open; the screen keeps it, the store does not. */
private enum class PendingReset { Current, All, Factory }

// The medium and loud layer starts on the velocity scale; releasing a thumb plays the centre pad at that start, so its sample sounds.
@Composable
private fun LayerStartsRow(
    settings: Settings,
    onLayerStarts: (mediumFrom: Int, loudFrom: Int) -> Unit,
    onPreview: (strength: Int) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val lowestMedium = Settings.clampMediumFrom(HitStrength.MIN)
    RangeSliderRow(
        label = shown(stringResource(Res.string.settings_layers_label)),
        hint = shown(stringResource(Res.string.settings_layers_hint)),
        valueText =
            shown(stringResource(Res.string.settings_layers_value, settings.mediumFrom.toString(), settings.loudFrom.toString())),
        minBoundText = shown(lowestMedium.toString()),
        maxBoundText = shown(HitStrength.MAX.toString()),
        startDescription = stringResource(Res.string.settings_layers_medium_desc),
        endDescription = stringResource(Res.string.settings_layers_loud_desc),
        minValue = settings.mediumFrom,
        maxValue = settings.loudFrom,
        minBound = lowestMedium,
        maxBound = HitStrength.MAX,
        minUpperBound = lowestMedium + LAYER_GAP,
        onRangeChange = onLayerStarts,
        onReleasePreview = onPreview,
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsLayers"),
        minGap = LAYER_GAP,
    )
}
