package com.dpcraft.zenezing.ui.settings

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
import com.dpcraft.zenezing.domain.festive.PadShapeMode
import com.dpcraft.zenezing.domain.gesture.GestureSpan
import com.dpcraft.zenezing.domain.gesture.SlideEffect
import com.dpcraft.zenezing.domain.settings.AnimationRate
import com.dpcraft.zenezing.domain.settings.Settings
import com.dpcraft.zenezing.domain.settings.ThemeMode
import com.dpcraft.zenezing.domain.touch.HitStrength
import com.dpcraft.zenezing.services.state.api.Action
import com.dpcraft.zenezing.services.state.api.ActionSource
import com.dpcraft.zenezing.services.state.api.Back
import com.dpcraft.zenezing.services.state.api.Layer
import com.dpcraft.zenezing.services.state.api.OpenLayer
import com.dpcraft.zenezing.services.state.api.ResetAllPresets
import com.dpcraft.zenezing.services.state.api.ResetPreset
import com.dpcraft.zenezing.services.state.api.SetAnimationRate
import com.dpcraft.zenezing.services.state.api.SetCpuReadout
import com.dpcraft.zenezing.services.state.api.SetFormHits
import com.dpcraft.zenezing.services.state.api.SetFormInMs
import com.dpcraft.zenezing.services.state.api.SetFormOutMs
import com.dpcraft.zenezing.services.state.api.SetFullScreenSnow
import com.dpcraft.zenezing.services.state.api.SetGestureSpan
import com.dpcraft.zenezing.services.state.api.SetPadShape
import com.dpcraft.zenezing.services.state.api.SetShowFxTabs
import com.dpcraft.zenezing.services.state.api.SetShowNoteLabels
import com.dpcraft.zenezing.services.state.api.SetShowPro
import com.dpcraft.zenezing.services.state.api.SetSlideEffect
import com.dpcraft.zenezing.services.state.api.SetSparkles
import com.dpcraft.zenezing.services.state.api.SetTheme
import com.dpcraft.zenezing.services.state.api.SetVelocityRange
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.services.state.api.canResetAllSounds
import com.dpcraft.zenezing.services.state.api.resettablePlayingSound
import com.dpcraft.zenezing.ui.components.ConfirmDialog
import com.dpcraft.zenezing.ui.components.Divider
import com.dpcraft.zenezing.ui.components.NavRow
import com.dpcraft.zenezing.ui.components.Page
import com.dpcraft.zenezing.ui.components.RangeSliderRow
import com.dpcraft.zenezing.ui.components.SegmentedRow
import com.dpcraft.zenezing.ui.components.SliderRow
import com.dpcraft.zenezing.ui.components.ToggleRow
import com.dpcraft.zenezing.ui.components.stepIndexAt
import com.dpcraft.zenezing.ui.components.stepPosition
import com.dpcraft.zenezing.ui.markers.UiLog
import com.dpcraft.zenezing.ui.markers.rememberUiLineWriter
import com.dpcraft.zenezing.ui.markers.uiTarget
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.common_cancel
import com.dpcraft.zenezing.ui.resources.common_done
import com.dpcraft.zenezing.ui.resources.common_off
import com.dpcraft.zenezing.ui.resources.common_on
import com.dpcraft.zenezing.ui.resources.common_reset
import com.dpcraft.zenezing.ui.resources.pad_layout_note_names
import com.dpcraft.zenezing.ui.resources.settings_about_caption
import com.dpcraft.zenezing.ui.resources.settings_about_label
import com.dpcraft.zenezing.ui.resources.settings_cpu_readout_label
import com.dpcraft.zenezing.ui.resources.settings_export_state_label
import com.dpcraft.zenezing.ui.resources.settings_full_screen_snow_hint
import com.dpcraft.zenezing.ui.resources.settings_full_screen_snow_label
import com.dpcraft.zenezing.ui.resources.settings_gesture_span_extra_long
import com.dpcraft.zenezing.ui.resources.settings_gesture_span_label
import com.dpcraft.zenezing.ui.resources.settings_gesture_span_long
import com.dpcraft.zenezing.ui.resources.settings_gesture_span_medium
import com.dpcraft.zenezing.ui.resources.settings_gesture_span_short
import com.dpcraft.zenezing.ui.resources.settings_import_state_label
import com.dpcraft.zenezing.ui.resources.settings_reset_all_label
import com.dpcraft.zenezing.ui.resources.settings_reset_all_text
import com.dpcraft.zenezing.ui.resources.settings_reset_all_title
import com.dpcraft.zenezing.ui.resources.settings_reset_current_label
import com.dpcraft.zenezing.ui.resources.settings_reset_current_text
import com.dpcraft.zenezing.ui.resources.settings_reset_current_title
import com.dpcraft.zenezing.ui.resources.settings_show_fx_tabs_label
import com.dpcraft.zenezing.ui.resources.settings_show_pro_label
import com.dpcraft.zenezing.ui.resources.settings_slide_effect_crosshair
import com.dpcraft.zenezing.ui.resources.settings_slide_effect_label
import com.dpcraft.zenezing.ui.resources.settings_slide_effect_magic_trail
import com.dpcraft.zenezing.ui.resources.settings_slide_effect_off
import com.dpcraft.zenezing.ui.resources.settings_sparkles_label
import com.dpcraft.zenezing.ui.resources.settings_theme_christmas
import com.dpcraft.zenezing.ui.resources.settings_theme_dark
import com.dpcraft.zenezing.ui.resources.settings_theme_label
import com.dpcraft.zenezing.ui.resources.settings_theme_light
import com.dpcraft.zenezing.ui.resources.settings_title
import com.dpcraft.zenezing.ui.resources.settings_velocity_fixed_value
import com.dpcraft.zenezing.ui.resources.settings_velocity_hint
import com.dpcraft.zenezing.ui.resources.settings_velocity_label
import com.dpcraft.zenezing.ui.resources.settings_velocity_max_bound
import com.dpcraft.zenezing.ui.resources.settings_velocity_max_desc
import com.dpcraft.zenezing.ui.resources.settings_velocity_min_bound
import com.dpcraft.zenezing.ui.resources.settings_velocity_min_desc
import com.dpcraft.zenezing.ui.resources.settings_velocity_range_value
import com.dpcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings screen root: reads the settings slice from [state], passes values down, and turns callbacks into store actions;
 * [onPreviewNote] plays a velocity preview at a hit strength. [cpuReadoutAvailable] (debug and measure builds) shows the CPU readout's
 * switch; [stateFile] (debug and measure builds; null in release) shows the Export state and Import state rows.
 */
@Suppress("LongParameterList") // The screen root's store, platform hooks and build-type flag.
@Composable
fun SettingsScreen(
    state: State,
    dispatch: (Action) -> Unit,
    onPreviewNote: (strength: Int) -> Unit,
    uiLog: UiLog?,
    padLayoutChoices: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    cpuReadoutAvailable: Boolean = false,
    stateFile: StateFileActions? = null,
) {
    SettingsContent(
        settings = state.settings,
        onTheme = { dispatch(SetTheme(it, ActionSource.User)) },
        onShowFxTabs = { dispatch(SetShowFxTabs(it, ActionSource.User)) },
        onShowPro = { dispatch(SetShowPro(it, ActionSource.User)) },
        onShowNoteLabels = { dispatch(SetShowNoteLabels(it, ActionSource.User)) },
        onVelocityRange = { min, max -> dispatch(SetVelocityRange(min, max, ActionSource.User)) },
        onPreviewVelocity = onPreviewNote,
        onGestureSpan = { dispatch(SetGestureSpan(it, ActionSource.User)) },
        onSlideEffect = { dispatch(SetSlideEffect(it, ActionSource.User)) },
        onPadShape = { dispatch(SetPadShape(it, ActionSource.User)) },
        onFormInMs = { dispatch(SetFormInMs(it, ActionSource.User)) },
        onFormOutMs = { dispatch(SetFormOutMs(it, ActionSource.User)) },
        onFormHits = { dispatch(SetFormHits(it, ActionSource.User)) },
        onSparkles = { dispatch(SetSparkles(it, ActionSource.User)) },
        onFullScreenSnow = { dispatch(SetFullScreenSnow(it, ActionSource.User)) },
        onAnimationRate = { dispatch(SetAnimationRate(it, ActionSource.User)) },
        resetCurrentShown = resettablePlayingSound(state) != null,
        onResetCurrent = { resettablePlayingSound(state)?.let { dispatch(ResetPreset(it.id, ActionSource.User)) } },
        resetAllShown = canResetAllSounds(state),
        onResetAll = { dispatch(ResetAllPresets(ActionSource.User)) },
        onCpuReadout = if (cpuReadoutAvailable) ({ dispatch(SetCpuReadout(it, ActionSource.User)) }) else null,
        stateFile = stateFile,
        onAbout = { dispatch(OpenLayer(Layer.About, ActionSource.User)) },
        onDone = { dispatch(Back(ActionSource.User)) },
        uiLog = uiLog,
        padLayoutChoices = padLayoutChoices,
        modifier = modifier,
    )
}

@Suppress("LongParameterList", "LongMethod") // Internal stateless content composable for SettingsScreen and previews: a column of rows.
@Composable
internal fun SettingsContent(
    settings: Settings,
    onTheme: (ThemeMode) -> Unit,
    onShowFxTabs: (Boolean) -> Unit,
    onShowPro: (Boolean) -> Unit,
    onShowNoteLabels: (Boolean) -> Unit,
    padLayoutChoices: @Composable () -> Unit,
    onVelocityRange: (min: Int, max: Int) -> Unit,
    onPreviewVelocity: (strength: Int) -> Unit,
    onGestureSpan: (GestureSpan) -> Unit,
    onSlideEffect: (SlideEffect) -> Unit,
    onPadShape: (PadShapeMode) -> Unit,
    onFormInMs: (Int) -> Unit,
    onFormOutMs: (Int) -> Unit,
    onFormHits: (Int) -> Unit,
    onSparkles: (Boolean) -> Unit,
    onFullScreenSnow: (Boolean) -> Unit,
    onAnimationRate: (AnimationRate) -> Unit,
    // False hides the Reset current row and its confirm (no factory Sound is playing).
    resetCurrentShown: Boolean,
    onResetCurrent: () -> Unit,
    resetAllShown: Boolean,
    onResetAll: () -> Unit,
    // Null hides the CPU readout's switch (release builds).
    onCpuReadout: ((Boolean) -> Unit)?,
    // Null hides the Export state and Import state rows (release builds).
    stateFile: StateFileActions?,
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
            // The festive effects' rows under the theme, only where the theme draws them (owner 2026-12-18).
            val theme = AppTheme.values
            if (theme.padSkin != null) {
                PadShapeRows(
                    settings.padShape,
                    settings.formInMs,
                    settings.formOutMs,
                    settings.formHits,
                    onPadShape,
                    onFormInMs,
                    onFormOutMs,
                    onFormHits,
                    uiLog,
                    shown,
                )
                Divider()
            }
            if (theme.hitEffect != null) {
                OnOffRow(Res.string.settings_sparkles_label, settings.sparkles, onSparkles, uiLog, "settingsSparkles", shown)
                Divider()
            }
            // Only where the theme has a Stage: the snow is the Stage's festive effect (the Stage scene's area or the whole window).
            if (theme.stage != null) {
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
            }
            OnOffRow(Res.string.settings_show_fx_tabs_label, settings.showFxTabs, onShowFxTabs, uiLog, "settingsShowFxTabs", shown)
            Divider()
            OnOffRow(Res.string.settings_show_pro_label, settings.showPro, onShowPro, uiLog, "settingsShowPro", shown)
            Divider()
            // The same setting as the pad layout picker's switch, so it is found without opening the picker (owner 2026-12-17).
            OnOffRow(Res.string.pad_layout_note_names, settings.showNoteLabels, onShowNoteLabels, uiLog, "settingsNoteNames", shown)
            Divider()
            padLayoutChoices()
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
            GestureSpanRow(settings.gestureSpan, onGestureSpan, uiLog, shown)
            Divider()
            SlideEffectRow(settings.slideEffect, onSlideEffect, uiLog, shown)
            Divider()
            if (onCpuReadout != null) {
                OnOffRow(Res.string.settings_cpu_readout_label, settings.cpuReadout, onCpuReadout, uiLog, "settingsCpuReadout", shown)
                Divider()
            }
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
            if (stateFile != null) {
                ActionRow(
                    text = shown(stringResource(Res.string.settings_export_state_label)),
                    onClick = stateFile.onExport,
                    modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsExportState"),
                )
                Divider()
                ActionRow(
                    text = shown(stringResource(Res.string.settings_import_state_label)),
                    onClick = stateFile.onImport,
                    modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsImportState"),
                )
                Divider()
            }
            NavRow(
                label = shown(stringResource(Res.string.settings_about_label)),
                caption = shown(stringResource(Res.string.settings_about_caption)),
                onClick = onAbout,
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsAbout"),
            )
        }
    }
}

@Composable
@Suppress("LongParameterList") // The row's value, callback and log target, and the preview's text hook.
private fun OnOffRow(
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
private fun SlideEffectRow(effect: SlideEffect, onSlideEffect: (SlideEffect) -> Unit, uiLog: UiLog?, shown: (String) -> String) {
    val effects = SlideEffect.entries
    SegmentedRow(
        label = shown(stringResource(Res.string.settings_slide_effect_label)),
        items = effects.map { shown(stringResource(slideEffectName(it))) },
        selected = effect.ordinal,
        onSelect = { onSlideEffect(effects[it]) },
        modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsSlideEffect"),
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

/** Which Reset confirm is open; the screen keeps it, the store does not. */
private enum class PendingReset { Current, All }
