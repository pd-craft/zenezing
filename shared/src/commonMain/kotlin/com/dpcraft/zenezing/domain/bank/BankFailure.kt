package com.dpcraft.zenezing.domain.bank

/** Why a bank did not reach the engine; the details are logged where it happened. */
enum class BankFailure {
    /** The build has no `manifest.json`: it was made without samples. */
    NoSamples,

    /** The manifest did not parse or broke a rule of its format (ManifestReader). */
    InvalidManifest,

    /** The manifest has no bank of that id. */
    UnknownBank,

    /** A sample file is missing or could not be read. */
    UnreadableFile,

    /** A sample file did not decode, or its header differs from the manifest. */
    InvalidClip,

    /** The engine refused the clips or the bank (clip table or command queue full). */
    EngineFull,

    /** An engine call threw while the bank was handed over (a programmer error; debug builds crash on it). */
    EngineError,
}
