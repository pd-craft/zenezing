package com.pdcraft.zenezing.ui.instrument

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.pdcraft.zenezing.domain.bank.layoutNotes
import com.pdcraft.zenezing.domain.gesture.GestureSpan
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.pitch.NO_MIDI
import com.pdcraft.zenezing.domain.settings.AnimationRate
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.domain.touch.PadLayoutMode
import com.pdcraft.zenezing.domain.touch.PianoShown
import com.pdcraft.zenezing.domain.touch.pianoBlackShare
import com.pdcraft.zenezing.ui.theme.AppTheme

@Composable
private fun PianoPreview(shown: PianoShown, themeMode: ThemeMode) {
    AppTheme(themeMode = themeMode) {
        PianoCanvas(
            onPadDown = { _, _, _, _, _, _ -> true },
            traceFlash = null,
            uiLog = null,
            shown = shown,
            blackShare = pianoBlackShare(shown, viewOpen = false),
            padNotes = layoutNotes(PadLayoutMode.Piano).map { if (shown == PianoShown.Kit) NO_MIDI else it },
            showNoteLabels = true,
            velocityRange = FULL_VELOCITY_RANGE,
            volumeRange = DEFAULT_VOLUME_RANGE,
            gestures = NoGestures,
            gesture = NO_GESTURE,
            gestureSpan = GestureSpan.DEFAULT,
            animationRate = AnimationRate.DEFAULT,
            slideEffect = SlideEffect.DEFAULT,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** The keys' room on a Pixel 7 in landscape under the strip (dp), here and below. */
@Preview(widthDp = 814, heightDp = 319)
@Composable
private fun PianoWideDarkPreview() = PianoPreview(PianoShown.Wide, ThemeMode.Dark)

@Preview(widthDp = 814, heightDp = 319)
@Composable
private fun PianoDenseLightPreview() = PianoPreview(PianoShown.Dense, ThemeMode.Light)

@Preview(widthDp = 814, heightDp = 319)
@Composable
private fun PianoTwoRowsChristmasPreview() = PianoPreview(PianoShown.TwoRows, ThemeMode.Christmas)

@Preview(widthDp = 814, heightDp = 319)
@Composable
private fun PianoKitDarkPreview() = PianoPreview(PianoShown.Kit, ThemeMode.Dark)
