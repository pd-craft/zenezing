package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.touch.PadConfig

private const val PERCENT_TO_FRACTION = 100f
private const val MS_PER_SECOND = 1000f
private const val COMPRESSOR_MAKEUP_FRACTION = 0.5f

/** Filter Resonance at 100 %: the Lowpass Q at the row's top (0 % = Q 1, no peak). */
const val FILTER_RESONANCE_MAX_Q = 5.5f

/** Compressor Amount 100 %: the threshold in dB; Amount a gives threshold a × this. */
const val COMPRESSOR_THRESHOLD_DB = -30f

/** Compressor Amount 100 %: the ratio above 1; Amount a gives ratio 1 + a × this. */
const val COMPRESSOR_RATIO_SPAN = 5f

/** Pad Buses option index → active pad buses: 1 shares one bus (one Filter and Distortion) across pads, all gives each its own. */
private val PAD_BUS_COUNTS = floatArrayOf(1f, 4f, PadConfig.PAD_BUS_COUNT.toFloat())

/** Limiter option index → dB its ceiling lies below 0 dBFS; the engine takes up to kLimiterMaxDepthDb (engine/dsp/output_stage.h). */
private val LIMITER_DEPTHS_DB = floatArrayOf(0f, 1f, 3f, 6f)

// The engine's start values repeat these maps (EngineTable.startValues); EngineTableTests rejects a mismatch.

/**
 * Engine value of one target of [row] at row value [value]: an Off top end ([ParameterRow.isOffAtMax]) gives 0, else
 * [map]. Compressor Amount drives four targets along one curve: make-up restores half the gain a 0 dBFS peak loses.
 */
fun engineValue(row: ParameterRow, map: EngineValueMap, value: Float): Float {
    if (row.isOffAtMax(value)) return 0f
    val amount = value / PERCENT_TO_FRACTION
    val threshold = COMPRESSOR_THRESHOLD_DB * amount
    val ratio = 1f + COMPRESSOR_RATIO_SPAN * amount
    return when (map) {
        EngineValueMap.Identity -> value
        EngineValueMap.Fraction -> amount
        EngineValueMap.ResonanceQ -> 1f + amount * (FILTER_RESONANCE_MAX_Q - 1f)
        EngineValueMap.MsToSeconds -> value / MS_PER_SECOND
        EngineValueMap.CompressorThreshold -> threshold
        EngineValueMap.CompressorRatio -> ratio
        EngineValueMap.CompressorMakeup -> COMPRESSOR_MAKEUP_FRACTION * -threshold * (1f - 1f / ratio)
        EngineValueMap.CompressorSidechain -> 0f
        EngineValueMap.PadBusCount -> PAD_BUS_COUNTS[value.toInt()]
        EngineValueMap.LimiterDepthDb -> LIMITER_DEPTHS_DB[value.toInt()]
    }
}
