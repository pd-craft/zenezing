package com.pdcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.ButtonStyle
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.LogoMark
import com.pdcraft.zenezing.ui.components.Page
import com.pdcraft.zenezing.ui.components.PageActionButton
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.about_app_licence
import com.pdcraft.zenezing.ui.resources.about_dedication
import com.pdcraft.zenezing.ui.resources.about_licences_heading
import com.pdcraft.zenezing.ui.resources.about_privacy_body
import com.pdcraft.zenezing.ui.resources.about_privacy_heading
import com.pdcraft.zenezing.ui.resources.about_privacy_link
import com.pdcraft.zenezing.ui.resources.about_signature_greeting
import com.pdcraft.zenezing.ui.resources.about_signature_name
import com.pdcraft.zenezing.ui.resources.about_sounds_body
import com.pdcraft.zenezing.ui.resources.about_sounds_heading
import com.pdcraft.zenezing.ui.resources.about_third_party_heading
import com.pdcraft.zenezing.ui.resources.about_third_party_title
import com.pdcraft.zenezing.ui.resources.about_title
import com.pdcraft.zenezing.ui.resources.about_version
import com.pdcraft.zenezing.ui.resources.common_back
import com.pdcraft.zenezing.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** The full third-party software licence texts (Compose resource file; the app ships no other copy). */
private const val THIRD_PARTY_NOTICES_PATH = "files/licences.txt"

/** The privacy policy page (GitHub Pages of the public repo, `docs/privacy/index.html`). */
private const val PRIVACY_POLICY_URL = "https://pd-craft.github.io/zenezing/privacy/"

/**
 * About screen: logo, name, version, dedication, the app's licence, privacy, then the third-party licences (read on [loader]);
 * Back returns.
 */
@Suppress("LongParameterList") // The page's app info, back hook, UI log and background dispatcher, then its modifier and text hook.
@Composable
internal fun AboutScreen(
    appInfo: AppInfo,
    onBack: () -> Unit,
    uiLog: UiLog?,
    loader: CoroutineDispatcher,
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
            verticalArrangement = Arrangement.spacedBy(spacing.large),
            horizontalAlignment = Alignment.Start,
        ) {
            LogoMark(description = null)
            AboutAppInfo(appInfo = appInfo, shown = shown)
            Column(verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                AppText(shown(stringResource(Res.string.about_dedication)), TextRole.Body)
                Column(
                    modifier = Modifier.align(Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(spacing.labelGap),
                    horizontalAlignment = Alignment.End,
                ) {
                    AppText(shown(stringResource(Res.string.about_signature_greeting)), TextRole.Signature)
                    AppText(shown(stringResource(Res.string.about_signature_name)), TextRole.Signature)
                }
            }
            Divider()
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                AppText(shown(stringResource(Res.string.about_licences_heading)), TextRole.Heading)
                AppText(shown(stringResource(Res.string.about_app_licence)), TextRole.Body)
            }
            Divider()
            AboutPrivacy(uiLog = uiLog, shown = shown)
            Divider()
            AppText(shown(stringResource(Res.string.about_third_party_title)), TextRole.Title)
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                AppText(shown(stringResource(Res.string.about_sounds_heading)), TextRole.Heading)
                AppText(shown(stringResource(Res.string.about_sounds_body)), TextRole.Body)
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
                AppText(shown(stringResource(Res.string.about_third_party_heading)), TextRole.Heading)
                rememberThirdPartyNotices(loader)?.let { AppText(it, TextRole.Hint) }
            }
        }
    }
}

/** The notices file, read on [loader] (the resource reader reads on its caller's thread); null until read. */
@Composable
private fun rememberThirdPartyNotices(loader: CoroutineDispatcher): String? =
    produceState<String?>(initialValue = null) {
        value = withContext(loader) { Res.readBytes(THIRD_PARTY_NOTICES_PATH).decodeToString() }
    }.value

@Composable
private fun AboutAppInfo(appInfo: AppInfo, shown: (String) -> String) {
    val spacing = AppTheme.values.spacing
    Column(verticalArrangement = Arrangement.spacedBy(spacing.labelGap)) {
        AppText(shown(appInfo.appName), TextRole.Display)
        AppText(shown(stringResource(Res.string.about_version, appInfo.versionName, appInfo.versionCode.toString())), TextRole.Body)
    }
}

@Composable
private fun AboutPrivacy(uiLog: UiLog?, shown: (String) -> String) {
    val spacing = AppTheme.values.spacing
    val uriHandler = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(spacing.small)) {
        AppText(shown(stringResource(Res.string.about_privacy_heading)), TextRole.Heading)
        AppText(shown(stringResource(Res.string.about_privacy_body)), TextRole.Body)
        PageActionButton(
            text = shown(stringResource(Res.string.about_privacy_link)),
            onClick = {
                // The Android handler throws this when no app opens web links; the tap then does nothing.
                try {
                    uriHandler.openUri(PRIVACY_POLICY_URL)
                } catch (_: IllegalArgumentException) {
                    uiLog?.write("aboutPrivacy: no app opens the link")
                }
            },
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "aboutPrivacy"),
            style = ButtonStyle.Secondary,
        )
    }
}
