package com.dpcraft.zenezing.domain.catalogue

/**
 * The 14 FX panel cards in exact audio signal-path order (voice stage → pad bus → master bus),
 * matching `engine/chain/chain_definition.cpp` plus voice-stage Pitch and Input.
 * [key] is the stable persisted id (never renamed).
 */
enum class FxCardId(
    val key: String,
    val effect: Effect?,
) {
    Pitch("pitch", null),
    Input("input", Effect.Input),
    Filter("filter", Effect.Filter),
    InputEq("input_eq", Effect.InputEq),
    LoFi("lofi", Effect.LoFi),
    Distortion("distortion", Effect.Distortion),
    Delay("delay", Effect.Delay),
    Chorus("chorus", Effect.Chorus),
    Shimmer("shimmer", Effect.Shimmer),
    Reverb("reverb", Effect.Reverb),
    OutputEq("output_eq", Effect.OutputEq),
    Compressor("compressor", Effect.Compressor),
    Output("output", Effect.Output),
    ;

    companion object {
        /** Tabs shown on first start before presets (wave 6) persist per-preset visibility. */
        val DEFAULT_VISIBLE: Set<FxCardId> = setOf(Input, Output)
    }
}

/** One-tap setting of several rows of one effect (Reverb Room / Hall / Cave / Infinite); [key] maps to a string resource. */
data class EffectChip(
    val effect: Effect,
    val key: String,
    val values: List<Pair<String, Float>>,
)
