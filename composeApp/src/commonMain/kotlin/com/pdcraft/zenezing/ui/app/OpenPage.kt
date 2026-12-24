package com.pdcraft.zenezing.ui.app

import com.pdcraft.zenezing.services.state.api.Layer

/** The page shown over the instrument: the topmost page of the open [layers] (topmost last), also under a pop-up; null: none is open. */
internal fun openPage(layers: List<Layer>): Layer? =
    layers.lastOrNull { layer ->
        when (layer) {
            Layer.Settings, Layer.About, Layer.Help -> true
            Layer.BankPicker, Layer.PadLayoutPicker -> false
        }
    }
