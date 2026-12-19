package com.dpcraft.zenezing.ui.fx

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.dpcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.dpcraft.zenezing.services.state.api.PlayView
import com.dpcraft.zenezing.services.state.api.State
import com.dpcraft.zenezing.ui.resources.Res
import com.dpcraft.zenezing.ui.resources.bank_electro_flute
import com.dpcraft.zenezing.ui.theme.AppTheme
import com.dpcraft.zenezing.ui.theme.atHeadroom
import org.jetbrains.compose.resources.stringResource

/** The FX list at the start state with every string at headroom length: no text may be cut. */
@Preview
@Composable
private fun FxListHeadroomPreview() {
    AppTheme {
        FxList(
            State.initial(ParameterCatalogue.rows),
            dispatch = {},
            view = PlayView.Quick,
            shown = ::atHeadroom,
            currentBankName = null,
            onOpenInstrument = {},
            uiLog = null,
            modifier = Modifier,
        )
    }
}

/** The Pro view with the longest bank name at headroom length: the Instrument row's caption is not cut. */
@Preview
@Composable
private fun FxListProHeadroomPreview() {
    AppTheme {
        FxList(
            State.initial(ParameterCatalogue.rows),
            dispatch = {},
            view = PlayView.Pro,
            shown = ::atHeadroom,
            currentBankName = stringResource(Res.string.bank_electro_flute),
            onOpenInstrument = {},
            uiLog = null,
            modifier = Modifier,
        )
    }
}
