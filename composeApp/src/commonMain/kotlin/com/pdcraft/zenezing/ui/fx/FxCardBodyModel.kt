package com.pdcraft.zenezing.ui.fx

import com.pdcraft.zenezing.domain.catalogue.EffectChip
import com.pdcraft.zenezing.domain.catalogue.FxCardId
import com.pdcraft.zenezing.domain.catalogue.ParameterId

/** One card's body inputs: its plain values and the callbacks its controls call, built by `rememberCardBody` (FxListScreen.kt). */
internal data class FxCardBodyModel(
    val cardId: FxCardId,
    val rowIds: List<ParameterId>,
    /** Each row's value at rest (no slide), in [rowIds] order. */
    val resting: List<Float>,
    val chips: List<EffectChip>,
    val pickedChipIndex: Int,
    val onSetParameter: (ParameterId, Float) -> Unit,
    val onTranspose: (Int) -> Unit,
    val onOctave: (Int) -> Unit,
    val onFineTuneCents: (Int) -> Unit,
)
