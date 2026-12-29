package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.FoundRow
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import com.pdcraft.zenezing.domain.touch.HitStrength

/**
 * The Input Volume rows' values packed for [HitStrength.gain]: the hit gain's dB at the softest and at the hardest hit. Its callers run
 * outside the note path (two text-key searches per call, a cold path); a hit reads only the packed Int. A catalogue without the rows
 * plays their defaults.
 */
fun hitVolumeDb(state: State): Int {
    val min = ParameterCatalogue.find(state.rows, ParameterCatalogue.KEY_INPUT_VOLUME_MIN)
    val max = ParameterCatalogue.find(state.rows, ParameterCatalogue.KEY_INPUT_VOLUME_MAX)
    if (min !is FoundRow.At || max !is FoundRow.At) return ParameterCatalogue.defaultHitVolumeDb
    return HitStrength.packDbRange(state.base(min.id), state.base(max.id))
}
