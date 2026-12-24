package com.pdcraft.zenezing.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import com.pdcraft.zenezing.domain.festive.PadShapeMode
import com.pdcraft.zenezing.domain.gesture.SlideEffect
import com.pdcraft.zenezing.domain.settings.Settings
import com.pdcraft.zenezing.ui.components.AppText
import com.pdcraft.zenezing.ui.components.Divider
import com.pdcraft.zenezing.ui.components.TextRole
import com.pdcraft.zenezing.ui.markers.UiLog
import com.pdcraft.zenezing.ui.markers.rememberUiLineWriter
import com.pdcraft.zenezing.ui.markers.uiTarget
import com.pdcraft.zenezing.ui.resources.Res
import com.pdcraft.zenezing.ui.resources.settings_cpu_readout_label
import com.pdcraft.zenezing.ui.resources.settings_developer_title
import com.pdcraft.zenezing.ui.resources.settings_export_state_label
import com.pdcraft.zenezing.ui.resources.settings_import_state_label
import com.pdcraft.zenezing.ui.resources.settings_sparkles_label
import com.pdcraft.zenezing.ui.theme.AppTheme
import org.jetbrains.compose.resources.stringResource

/**
 * The developer block at the bottom of Settings, in the debug and measure builds only: its heading, the pad shape rows and the sparkles
 * switch (where the theme draws them), the slide effect, the CPU readout switch, Export state and Import state.
 */
@Suppress("LongParameterList") // The block's slice of the settings, its callbacks, the state file actions and the log and text hooks.
@Composable
internal fun DeveloperRows(
    settings: Settings,
    onPadShape: (PadShapeMode) -> Unit,
    onFormInMs: (Int) -> Unit,
    onFormOutMs: (Int) -> Unit,
    onFormHits: (Int) -> Unit,
    onSparkles: (Boolean) -> Unit,
    onSlideEffect: (SlideEffect) -> Unit,
    onCpuReadout: (Boolean) -> Unit,
    stateFile: StateFileActions,
    uiLog: UiLog?,
    shown: (String) -> String,
) {
    val theme = AppTheme.values
    val spacing = theme.spacing
    Column {
        Divider()
        AppText(
            shown(stringResource(Res.string.settings_developer_title)),
            TextRole.Title,
            Modifier.padding(horizontal = spacing.medium, vertical = spacing.rowPadding).semantics { heading() },
        )
        if (theme.padSkin != null) {
            PadShapeRows(
                settings.padShape,
                settings.formInMs,
                settings.formOutMs,
                settings.formHits,
                onPadShape,
                onFormInMs,
                onFormOutMs,
                onFormHits,
                uiLog,
                shown,
            )
            Divider()
        }
        if (theme.hitEffect != null) {
            OnOffRow(Res.string.settings_sparkles_label, settings.sparkles, onSparkles, uiLog, "settingsSparkles", shown)
            Divider()
        }
        SlideEffectRow(settings.slideEffect, onSlideEffect, uiLog, shown)
        Divider()
        OnOffRow(Res.string.settings_cpu_readout_label, settings.cpuReadout, onCpuReadout, uiLog, "settingsCpuReadout", shown)
        Divider()
        ActionRow(
            text = shown(stringResource(Res.string.settings_export_state_label)),
            onClick = stateFile.onExport,
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsExportState"),
        )
        Divider()
        ActionRow(
            text = shown(stringResource(Res.string.settings_import_state_label)),
            onClick = stateFile.onImport,
            modifier = Modifier.uiTarget(rememberUiLineWriter(uiLog), "settingsImportState"),
        )
    }
}
