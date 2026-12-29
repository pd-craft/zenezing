package com.pdcraft.zenezing.ui.help

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.GlyphIcon
import com.pdcraft.zenezing.ui.components.Page
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.components.PlayIcon
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.common_back
import com.pdcraft.zenezing.ui.resources.demo_play
import com.pdcraft.zenezing.ui.resources.help_bluetooth_body
import com.pdcraft.zenezing.ui.resources.help_bluetooth_title
import com.pdcraft.zenezing.ui.resources.help_demo_body
import com.pdcraft.zenezing.ui.resources.help_demo_other_layout
import com.pdcraft.zenezing.ui.resources.help_demo_title
import com.pdcraft.zenezing.ui.resources.help_dropouts_body
import com.pdcraft.zenezing.ui.resources.help_dropouts_title
import com.pdcraft.zenezing.ui.resources.help_playing_body
import com.pdcraft.zenezing.ui.resources.help_playing_title
import com.pdcraft.zenezing.ui.resources.help_slides_body
import com.pdcraft.zenezing.ui.resources.help_slides_title
import com.pdcraft.zenezing.ui.resources.help_sounds_body
import com.pdcraft.zenezing.ui.resources.help_sounds_title
import com.pdcraft.zenezing.ui.resources.help_title
import com.pdcraft.zenezing.ui.resources.help_views_body
import com.pdcraft.zenezing.ui.resources.help_views_title
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Help screen: the demo song first, then every [HelpTopic] in order, title and text; Back returns. [onPlayDemo] plays the song (null:
 * the pads are another layout than the song's, and the page says what to choose).
 */
@Composable
internal fun HelpScreen(
    onBack: () -> Unit,
    onPlayDemo: (() -> Unit)?,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    val spacing = AppTheme.values.spacing
    val uiWriter = rememberUiLineWriter(uiLog)
    Page(
        title = shown(stringResource(Res.string.help_title)),
        actionText = shown(stringResource(Res.string.common_back)),
        onAction = onBack,
        modifier = modifier,
        actionModifier = Modifier.uiTarget(uiWriter, "helpBack"),
        actionStyle = ButtonStyle.Secondary,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.large),
            verticalArrangement = Arrangement.spacedBy(spacing.large),
            horizontalAlignment = Alignment.Start,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                AppText(shown(stringResource(Res.string.help_demo_title)), TextRole.Heading)
                AppText(shown(stringResource(Res.string.help_demo_body)), TextRole.Body)
                if (onPlayDemo == null) {
                    AppText(shown(stringResource(Res.string.help_demo_other_layout)), TextRole.Body)
                } else {
                    PageActionButton(
                        text = shown(stringResource(Res.string.demo_play)),
                        onClick = onPlayDemo,
                        modifier = Modifier.uiTarget(uiWriter, "helpDemo"),
                        leading = { GlyphIcon(PlayIcon) },
                    )
                }
            }
            for (topic in HelpTopic.entries) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                    AppText(shown(stringResource(topic.title)), TextRole.Heading)
                    AppText(shown(stringResource(topic.body)), TextRole.Body)
                }
            }
        }
    }
}

/** The help page's topics in reading order. */
internal enum class HelpTopic(val title: StringResource, val body: StringResource) {
    Playing(Res.string.help_playing_title, Res.string.help_playing_body),
    Slides(Res.string.help_slides_title, Res.string.help_slides_body),
    Sounds(Res.string.help_sounds_title, Res.string.help_sounds_body),
    Views(Res.string.help_views_title, Res.string.help_views_body),
    Dropouts(Res.string.help_dropouts_title, Res.string.help_dropouts_body),
    Bluetooth(Res.string.help_bluetooth_title, Res.string.help_bluetooth_body),
}
