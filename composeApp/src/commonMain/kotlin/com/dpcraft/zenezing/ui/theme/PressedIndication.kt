package com.dpcraft.zenezing.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.invalidateDraw
import kotlinx.coroutines.launch

/**
 * The theme's pressed role on every control: while pressed, the control's area takes [color] under its content (a ripple would draw
 * over the text, and Material's ripple ignores the theme's role).
 */
internal data class PressedIndication(val color: Color) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = PressedNode(interactionSource, color)
}

private class PressedNode(private val interactionSource: InteractionSource, private val color: Color) :
    Modifier.Node(),
    DrawModifierNode {
    // Main thread only: interactions arrive on the node's coroutine scope.
    private var presses = 0

    override fun onAttach() {
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                val before = presses
                presses =
                    when (interaction) {
                        is PressInteraction.Press -> presses + 1
                        is PressInteraction.Release, is PressInteraction.Cancel -> (presses - 1).coerceAtLeast(0)
                        else -> presses
                    }
                if ((before == 0) != (presses == 0)) invalidateDraw()
            }
        }
    }

    override fun ContentDrawScope.draw() {
        if (presses > 0) drawRect(color)
        drawContent()
    }
}
