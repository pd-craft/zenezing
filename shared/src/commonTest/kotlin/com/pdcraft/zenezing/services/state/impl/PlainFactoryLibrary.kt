package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.gesture.GestureSlots
import com.pdcraft.zenezing.domain.presets.FactoryPresets
import com.pdcraft.zenezing.domain.presets.PresetLibrary

/** The factory Sounds with every effect at its default and the factory gesture map: no test here depends on a shipped value. */
internal fun plainFactoryLibrary(): PresetLibrary =
    FactoryPresets.defaultLibrary().let { library ->
        library.copy(presets = library.presets.map { it.copy(rows = emptyMap(), gestures = GestureSlots.FACTORY) })
    }
