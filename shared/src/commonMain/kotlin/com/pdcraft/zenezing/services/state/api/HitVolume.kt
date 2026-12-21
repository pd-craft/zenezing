package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.touch.HitStrength

/**
 * The Input Volume rows' values packed for [HitStrength.gain]: the hit gain's dB at the softest and at the hardest hit, read once per
 * hit on the note path. A catalogue without the rows plays their defaults.
 */
fun hitVolumeDb(state: State): Int {
    val minId = ParameterCatalogue.find(state.rows, ParameterCatalogue.KEY_INPUT_VOLUME_MIN)
    val maxId = ParameterCatalogue.find(state.rows, ParameterCatalogue.KEY_INPUT_VOLUME_MAX)
    if (minId == null || maxId == null) return ParameterCatalogue.defaultHitVolumeDb
    return HitStrength.packDbRange(state.base(minId), state.base(maxId))
}
