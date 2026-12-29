package com.pdcraft.zenezing.domain.catalogue

import com.pdcraft.zenezing.domain.wire.WireKeyed

// The options of the catalogue's Choice rows. The entry order is the row's value and, unless the enum says otherwise, the engine's
// index (the choice comments of EngineParameter in engine/chain/chain_definition.h), so there a new option goes last.

/** Reverb Freeze, Low Cut. */
enum class OffOn(override val wireKey: String) : WireKeyed {
    Off("off"),
    On("on"),
}

enum class DelayMode(override val wireKey: String) : WireKeyed {
    Tape("tape"),
    PingPong("ping_pong"),
}

enum class FilterMode(override val wireKey: String) : WireKeyed {
    Manual("manual"),
    Swell("swell"),
}

/** The engine takes the depth of each entry in dB ([EngineValueMap.LimiterDepthDb]), not its index. */
enum class LimiterCeiling(override val wireKey: String) : WireKeyed {
    Off("off"),
    Minus1Db("minus_1_db"),
    Minus3Db("minus_3_db"),
    Minus6Db("minus_6_db"),
}

/** In the order of the engine's kDampingHoldShares (engine/dsp/voice.h). */
enum class DampingCurve(override val wireKey: String) : WireKeyed {
    Fade("fade"),
    HoldThird("hold_third"),
    HoldTwoThirds("hold_two_thirds"),
}

/** The engine takes the bus count of each entry ([EngineValueMap.PadBusCount]), not its index. */
enum class PadBuses(override val wireKey: String) : WireKeyed {
    One("bus_1"),
    Four("bus_4"),
    Nine("bus_9"),
}
