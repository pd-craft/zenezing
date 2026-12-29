package com.pdcraft.zenezing.ui.components

import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.pdcraft.zenezing.ui.theme.SliderLook

/** How a slider's bar is drawn under its labels: the fill up to the value line, and the skin's own layers. */
internal interface SliderSkin {
    /** Built once per bar size in `drawWithCache`; [flakeSeed] picks a frost bar's flake pattern (each slider its own). */
    fun CacheDrawScope.prepare(flakeSeed: Int): SliderBarPaint

    /** The fill from the bar's start to [lineX]; [plainFill] is the Studio colour. */
    fun DrawScope.drawFill(paint: SliderBarPaint, lineX: Float, plainFill: Color)
}

/** A skin's cached layers; each skin's own class carries them. */
internal interface SliderBarPaint

/** The Studio skin: one filled rectangle to the value line. */
internal object PlainSliderSkin : SliderSkin {
    private object NoPaint : SliderBarPaint

    override fun CacheDrawScope.prepare(flakeSeed: Int): SliderBarPaint = NoPaint

    override fun DrawScope.drawFill(paint: SliderBarPaint, lineX: Float, plainFill: Color) {
        if (lineX > 0f) drawRect(color = plainFill, size = Size(lineX, size.height))
    }
}

/** The skin that draws a bar of [look]. */
internal fun sliderSkinFor(look: SliderLook): SliderSkin =
    when (look) {
        SliderLook.Plain -> PlainSliderSkin
        is SliderLook.Frost -> FrostSliderSkin(look.frost)
    }
