package com.pdcraft.zenezing.ui.help

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.pdcraft.zenezing.domain.settings.ThemeMode
import com.pdcraft.zenezing.ui.theme.AppTheme
import com.pdcraft.zenezing.ui.theme.atHeadroom

@Preview
@Composable
private fun HelpLightPreview() {
    AppTheme(themeMode = ThemeMode.Light) {
        HelpScreen(onBack = {}, onPlayDemo = {}, uiLog = null)
    }
}

/** Help with every string at headroom length: no text may be cut. */
@Preview(widthDp = 360, heightDp = 640)
@Composable
private fun HelpHeadroomPreview() {
    AppTheme(themeMode = ThemeMode.Light) {
        HelpScreen(onBack = {}, onPlayDemo = {}, uiLog = null, shown = ::atHeadroom)
    }
}
