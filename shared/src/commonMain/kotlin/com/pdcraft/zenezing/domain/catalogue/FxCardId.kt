package com.pdcraft.zenezing.domain.catalogue

/**
 * The FX panel's items in Pro order: the three head items without an effect ([HEAD_ITEMS]), then the 13 cards in exact audio
 * signal-path order (voice stage → pad bus → master bus), matching `engine/chain/chain_definition.cpp` plus voice-stage Pitch
 * and Input.
 * [key] is the stable persisted id (never renamed).
 */
enum class FxCardId(
    val key: String,
    val effect: EffectOrNone,
) {
    Instrument("instrument", NoEffect),
    Shape("shape", NoEffect),
    Gestures("gestures", NoEffect),
    Pitch("pitch", NoEffect),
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
        /** The Quick tabs of a Sound whose saved form does not name any. */
        val DEFAULT_VISIBLE: Set<FxCardId> = setOf(Shape)

        /** The Pro view's head items: above the cards in Pro; all but [PRO_ONLY] a Quick tab each while visible. */
        val HEAD_ITEMS: Set<FxCardId> = setOf(Instrument, Shape, Gestures)

        /** Never a Quick tab, even when a saved Sound names it (0.4.0 and earlier saved Instrument as visible). */
        val PRO_ONLY: Set<FxCardId> = setOf(Instrument)
    }
}

/** One-tap setting of several rows of one effect (Reverb Room / Hall / Cave / Infinite); [key] maps to a string resource. */
data class EffectChip(
    val effect: Effect,
    val key: String,
    val values: List<Pair<String, Float>>,
)
