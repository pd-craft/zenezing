package com.pdcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.festive.HitEnvelope
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.festive.PadShapeStyle
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.SegmentedRow
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.components.wholeValueAt
import com.pdcraft.zenezing.ui.components.wholeValuePosition
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_unit_ms
import com.pdcraft.zenezing.ui.resources.settings_form_hits_label
import com.pdcraft.zenezing.ui.resources.settings_form_hits_value
import com.pdcraft.zenezing.ui.resources.settings_form_in_label
import com.pdcraft.zenezing.ui.resources.settings_form_out_label
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_by_hits
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_glow
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_glow_by_hits
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_label
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_off
import com.pdcraft.zenezing.ui.resources.settings_pad_shape_pop
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The pad shape time sliders' grid, in ms. */
private const val SHAPE_TIME_STEP_MS = 10

/**
 * The festive look's pad shape rows: the shape (the effect), its form-in and form-out times, and for the modes that count hits the hit
 * that turns a pad into its form. The Settings screen shows them only while its theme has the festive look.
 */
@Suppress("LongParameterList", "LongMethod") // The slice's four values and their callbacks: a column of rows.
@Composable
internal fun PadShapeRows(
    mode: PadShapeMode,
    formInMs: Int,
    formOutMs: Int,
    formHits: Int,
    onMode: (PadShapeMode) -> Unit,
    onFormInMs: (Int) -> Unit,
    onFormOutMs: (Int) -> Unit,
    onFormHits: (Int) -> Unit,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val modes = PadShapeMode.entries
    Column {
        SegmentedRow(
            label = shown(stringResource(Res.string.settings_pad_shape_label)),
            items = modes.map { shown(stringResource(modeName(it))) },
            selected = mode.ordinal,
            onSelect = { onMode(modes[it]) },
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsPadShape"),
        )
        Divider()
        SliderRow(
            label = shown(stringResource(Res.string.settings_form_in_label)),
            valueText = shown(stringResource(Res.string.common_unit_ms, formInMs.toString())),
            position = wholeValuePosition(formInMs, HitEnvelope.FORM_IN_MIN_MS, HitEnvelope.FORM_IN_MAX_MS),
            onPositionChange = { onFormInMs(wholeValueAt(it, HitEnvelope.FORM_IN_MIN_MS, HitEnvelope.FORM_IN_MAX_MS, SHAPE_TIME_STEP_MS)) },
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsFormIn"),
            onReset = { onFormInMs(HitEnvelope.FORM_IN_DEFAULT_MS) },
        )
        Divider()
        SliderRow(
            label = shown(stringResource(Res.string.settings_form_out_label)),
            valueText = shown(stringResource(Res.string.common_unit_ms, formOutMs.toString())),
            position = wholeValuePosition(formOutMs, HitEnvelope.FORM_OUT_MIN_MS, HitEnvelope.FORM_OUT_MAX_MS),
            onPositionChange = {
                onFormOutMs(wholeValueAt(it, HitEnvelope.FORM_OUT_MIN_MS, HitEnvelope.FORM_OUT_MAX_MS, SHAPE_TIME_STEP_MS))
            },
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsFormOut"),
            onReset = { onFormOutMs(HitEnvelope.FORM_OUT_DEFAULT_MS) },
        )
        if (mode == PadShapeMode.ByHits || mode == PadShapeMode.GlowByHits) {
            Divider()
            SliderRow(
                label = shown(stringResource(Res.string.settings_form_hits_label)),
                valueText = shown(pluralStringResource(Res.plurals.settings_form_hits_value, formHits, formHits.toString())),
                position = wholeValuePosition(formHits, PadShapeStyle.FORM_HITS_MIN, PadShapeStyle.FORM_HITS_MAX),
                onPositionChange = { onFormHits(wholeValueAt(it, PadShapeStyle.FORM_HITS_MIN, PadShapeStyle.FORM_HITS_MAX)) },
                modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsFormHits"),
                onReset = { onFormHits(PadShapeStyle.FORM_HITS) },
            )
        }
    }
}

private fun modeName(mode: PadShapeMode): StringResource =
    when (mode) {
        PadShapeMode.Off -> Res.string.settings_pad_shape_off
        PadShapeMode.Glow -> Res.string.settings_pad_shape_glow
        PadShapeMode.Pop -> Res.string.settings_pad_shape_pop
        PadShapeMode.ByHits -> Res.string.settings_pad_shape_by_hits
        PadShapeMode.GlowByHits -> Res.string.settings_pad_shape_glow_by_hits
    }
