package com.dpcraft.zenezing.domain.touch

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

    /** The top fraction of a pad's height that plays [HitStrength.MAX]; below it the strength falls linearly to [HitStrength.MIN]. */
    const val TOUCH_TOP = 0.05f

    // Hit gain in dB over the calibrated sample level at strength MAX and MIN. engine/core/engine.cpp kMaxHitGain holds TOP_DB as a
    // linear gain (its clamp of the hit gain).
    const val TOP_DB = 3.0
    const val BOTTOM_DB = -32.0

    // Sample layers by thirds of the strength range: 1–42 soft, 43–85 medium, 86–127 loud.
    const val MEDIUM_FROM = 43
    const val LOUD_FROM = 86
}

/** Sample layers per pad, numbered as HitStrength's layers; engine/core/engine.h kLayerCount holds the same number. */
const val LAYERS_PER_PAD = 3

/** Entries of a bank layout, index pad × [LAYERS_PER_PAD] + layer; engine/api/zenezing_engine.h ZENEZING_BANK_ENTRIES matches. */
const val BANK_LAYOUT_SIZE = PadConfig.MAX_PAD_COUNT * LAYERS_PER_PAD
