package com.pdcraft.zenezing.domain.touch

// The hit test (through the pad layout), the drawing, the bank layout size and the strength model read it; no other site types a pad
// count or a grid side.
/** The one pad configuration: grid shape and the touch-strength values. */
object PadConfig {
    const val ROWS = 3
    const val COLUMNS = 3

    // engine/chain/chain_definition.h kPadCount (its hand-kept twin) holds the same number; EngineTableTests checks the pad lanes
    // against it.
    /** Pad DSP buses: the lanes of a pad parameter and the Resonator's strings; pad k plays on bus k modulo the buses. */
    const val PAD_BUS_COUNT = 9

    // engine/core/engine.h kMaxPadCount and engine/api/zenezing_engine.h ZENEZING_MAX_PADS hold the same number.
    /** Playable pad slots: the most pads a bank layout holds. */
    const val MAX_PAD_COUNT = 36

    /**
     * The fraction of a pad's height at its loud end (a pad's top, a piano key's bottom) that plays [HitStrength.MAX]; from there the
     * strength falls linearly to [HitStrength.MIN].
     */
    const val TOUCH_TOP = 0.05f
}

/** Sample layers per pad, numbered as HitStrength's layers; engine/core/engine.h kLayerCount holds the same number. */
const val LAYERS_PER_PAD = 3

/** Entries of a bank layout, index pad × [LAYERS_PER_PAD] + layer; engine/api/zenezing_engine.h ZENEZING_BANK_ENTRIES matches. */
const val BANK_LAYOUT_SIZE = PadConfig.MAX_PAD_COUNT * LAYERS_PER_PAD
