package com.pdcraft.zenezing.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.ButtonLook
import com.pdcraft.zenezing.ui.theme.favouriteFaceAt

/**
 * One favourite Sound: its [label] on one line, centred, in the own face of its [slot] in the row. The chosen one has the theme's chosen
 * look (a chosen face, or a frame round its own) and its name in the chosen weight, so the state is never colour alone.
 * [loadingDescription] (null when not loading) puts a spinner at the button's end, spoken as it.
 * [pianoStrip]: the look of the piano's narrow strip, the smallest side padding and the caption size.
 */
@Suppress("LongParameterList") // Flat favourite texts and state; the caller arranges the buttons.
@Composable
internal fun FavouriteButton(
    label: String,
    description: String,
    selected: Boolean,
    slot: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    loadingDescription: String? = null,
    pianoStrip: Boolean = false,
) {
    val theme = AppTheme.values
    val look = theme.controls
    val ownFace = favouriteFaceAt(look.favouriteFaces, slot)
    val chosenFace = look.chosenButton
    val frame = look.favouriteFrame.takeIf { selected }
    val frameAlpha = rememberChosenFrameAlpha(selected, look.favouriteFrame)
    val contentColor by animateColorAsState(
        chosenFace.takeIf { selected }?.content ?: ownFace.content,
        theme.motion.spec(theme.motion.selectMs),
    )
    Box(
        modifier
            .heightIn(min = theme.sizes.touchTarget)
            .then(if (frame != null) Modifier.chosenFrame(frame, look.shape) { frameAlpha.value } else Modifier)
            .clip(look.shape)
            // Without a chosen face the button keeps its own: drawn here, its layer holds the name and the spinner too.
            .then(if (chosenFace == null) Modifier.face(ownFace, look.shape) else Modifier)
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (chosenFace != null) {
            // Keyed by the Boolean: ButtonLook has no equals, so a look key would fade again whenever the theme rebuilds it.
            Crossfade(
                targetState = selected,
                modifier = Modifier.matchParentSize(),
                animationSpec = theme.motion.spec(theme.motion.selectMs),
            ) { chosen ->
                Box(Modifier.fillMaxSize().face(if (chosen) chosenFace else ownFace, look.shape))
            }
        }
        // On the piano's strip a favourite is about 75 dp wide (Pixel 7 landscape, 2026-12-31): its name takes the smallest side padding
        // and the caption size, so the four factory names stay whole. The other rows keep the label size and their small padding.
        val sideSpacing = if (pianoStrip) theme.spacing.labelGap else theme.spacing.small
        val nameStyle = if (pianoStrip) theme.text.caption else theme.text.label
        // Equal room at both ends, so the name stays centred; the spinner's room while the bank loads.
        val labelSide =
            if (loadingDescription == null) sideSpacing else theme.sizes.loadingSpinner + sideSpacing + sideSpacing
        Text(
            text = label,
            style = nameStyle,
            color = contentColor,
            fontWeight = if (selected) look.chosenWeight else null,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = labelSide),
        )
        if (loadingDescription != null) {
            LoadingSpinner(
                description = loadingDescription,
                tint = contentColor,
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = sideSpacing),
            )
        }
    }
}

/** [face]'s fill or knit, and its outline when it has one. */
private fun Modifier.face(face: ButtonLook, shape: Shape): Modifier =
    buttonFace(face, shape).then(face.border?.let { Modifier.border(it, shape) } ?: Modifier)
