package com.dpcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.dpcraft.zenezing.ui.components.AppText
import com.dpcraft.zenezing.ui.components.ButtonStyle
import com.dpcraft.zenezing.ui.components.Divider
import com.dpcraft.zenezing.ui.components.Page
import com.dpcraft.zenezing.ui.components.PadGridMark
import com.dpcraft.zenezing.ui.components.TextRole
import com.dpcraft.zenezing.ui.markers.UiLog
import com.dpcraft.zenezing.ui.markers.rememberUiLineWriter
import com.dpcraft.zenezing.ui.markers.uiTarget
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.about_licences_body
import com.dpcraft.zenezing.ui.resources.about_licences_heading
import com.dpcraft.zenezing.ui.resources.about_title
import com.dpcraft.zenezing.ui.resources.about_version
import com.dpcraft.zenezing.ui.resources.common_back
import com.dpcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/** About screen: placeholder geometric 3×3 pad mark, app name, version, and open-source notices; Back returns to Settings. */
@Composable
fun AboutScreen(
    appInfo: AppInfo,
    onBack: () -> Unit,
    uiLog: UiLog?,
    modifier: Modifier = Modifier,
    shown: (String) -> String = { it },
) {
    val spacing = AppTheme.values.spacing
    Page(
        title = shown(stringResource(Res.string.about_title)),
        actionText = shown(stringResource(Res.string.common_back)),
        onAction = onBack,
        modifier = modifier,
        actionModifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "aboutBack"),
        actionStyle = ButtonStyle.Secondary,
    ) {
        Column(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(spacing.large),
            verticalArrangement = Arrangement.spacedBy(spacing.medium),
            horizontalAlignment = Alignment.Start,
        ) {
            PadGridMark()
            AboutAppInfo(appInfo = appInfo, shown = shown)
            Divider()
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                AppText(shown(stringResource(Res.string.about_licences_heading)), TextRole.Heading)
                AppText(shown(stringResource(Res.string.about_licences_body)), TextRole.Body)
            }
        }
    }
}

@Composable
private fun AboutAppInfo(appInfo: AppInfo, shown: (String) -> String) {
    val spacing = AppTheme.values.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.labelGap)) {
        AppText(shown(appInfo.appName), TextRole.Display)
        AppText(shown(stringResource(Res.string.about_version, appInfo.versionName, appInfo.versionCode.toString())), TextRole.Body)
    }
}

