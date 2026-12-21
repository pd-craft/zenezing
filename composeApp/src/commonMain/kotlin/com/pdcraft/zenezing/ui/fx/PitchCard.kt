package com.pdcraft.zenezing.ui.fx

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.domain.pitch.PitchMath
import com.pdcraft.zenezing.domain.pitch.PitchState
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.ui.components.SliderRow
import com.pdcraft.zenezing.ui.components.StepperRow
import com.pdcraft.zenezing.ui.components.wholeValueAt
import com.pdcraft.zenezing.ui.components.wholeValuePosition
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_minus_sign
import com.pdcraft.zenezing.ui.resources.common_plus_sign
import com.pdcraft.zenezing.ui.resources.common_unit_ct
import com.pdcraft.zenezing.ui.resources.common_unit_oct
import com.pdcraft.zenezing.ui.resources.common_unit_st
import com.pdcraft.zenezing.ui.resources.param_pitch_fine_tune_label
import com.pdcraft.zenezing.ui.resources.param_pitch_octave_label
import com.pdcraft.zenezing.ui.resources.param_pitch_transpose_label
import com.pdcraft.zenezing.ui.resources.stepper_decrease_desc
import com.pdcraft.zenezing.ui.resources.stepper_increase_desc
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs

/** Default preview hit strength before any pad has been played: the loudest medium-layer hit at the default layer starts. */
const val DEFAULT_PITCH_PREVIEW_STRENGTH = Settings.DEFAULT_LOUD_FROM - 1

/** Formats a signed integer with locale-free [glyphs]: `+` above 0, minus glyph below 0, no sign at 0. */
fun formatSignedInt(value: Int, glyphs: NumberGlyphs): String =
    when {
        value > 0 -> "${glyphs.plus}$value"
        value < 0 -> "${glyphs.minus}${abs(value)}"
        else -> "0"
    }

/** Pitch card controls: Transpose stepper, Octave stepper, and compact Fine tune slider. */
@Suppress("LongParameterList") // Stateless pitch card receiving state slice and callbacks.
@Composable
internal fun PitchCardControls(
    pitch: PitchState,
    glyphs: NumberGlyphs,
    onTranspose: (Int) -> Unit,
    onOctave: (Int) -> Unit,
    onFineTuneCents: (Int) -> Unit,
    shown: (String) -> String,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
) {
    val theme = AppTheme.values
    val minus = stringResource(Res.string.common_minus_sign)
    val plus = stringResource(Res.string.common_plus_sign)
    val transposeLabel = shown(stringResource(Res.string.param_pitch_transpose_label))
    val octaveLabel = shown(stringResource(Res.string.param_pitch_octave_label))
    val fineTuneLabel = shown(stringResource(Res.string.param_pitch_fine_tune_label))
    val sliderLine = rememberUiLineWriter(uiLog)

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(theme.spacing.labelGap)) {
        StepperRow(
            label = transposeLabel,
            valueText = shown(stringResource(Res.string.common_unit_st, formatSignedInt(pitch.transpose, glyphs))),
            decreaseSymbol = minus,
            increaseSymbol = plus,
            decreaseDescription = stringResource(Res.string.stepper_decrease_desc, transposeLabel),
            increaseDescription = stringResource(Res.string.stepper_increase_desc, transposeLabel),
            canDecrease = pitch.transpose > PitchMath.MIN_TRANSPOSE,
            canIncrease = pitch.transpose < PitchMath.MAX_TRANSPOSE,
            onDecrease = { onTranspose(pitch.transpose - 1) },
            onIncrease = { onTranspose(pitch.transpose + 1) },
        )
        StepperRow(
            label = octaveLabel,
            valueText = shown(stringResource(Res.string.common_unit_oct, formatSignedInt(pitch.octave, glyphs))),
            decreaseSymbol = minus,
            increaseSymbol = plus,
            decreaseDescription = stringResource(Res.string.stepper_decrease_desc, octaveLabel),
            increaseDescription = stringResource(Res.string.stepper_increase_desc, octaveLabel),
            canDecrease = pitch.octave > PitchMath.MIN_OCTAVE,
            canIncrease = pitch.octave < PitchMath.MAX_OCTAVE,
            onDecrease = { onOctave(pitch.octave - 1) },
            onIncrease = { onOctave(pitch.octave + 1) },
        )
        SliderRow(
            label = fineTuneLabel,
            valueText = shown(stringResource(Res.string.common_unit_ct, formatSignedInt(pitch.fineTuneCents, glyphs))),
            position = wholeValuePosition(pitch.fineTuneCents, PitchMath.MIN_FINE_TUNE_CENTS, PitchMath.MAX_FINE_TUNE_CENTS),
            onPositionChange = { onFineTuneCents(wholeValueAt(it, PitchMath.MIN_FINE_TUNE_CENTS, PitchMath.MAX_FINE_TUNE_CENTS)) },
            onReset = { onFineTuneCents(0) },
            trackModifier = Modifier.uiTarget(sliderLine, "slider.pitch.fine_tune"),
        )
    }
}
