package com.pdcraft.zenezing.domain.bank

/** Why a bank did not reach the engine; the details are logged where it happened. */
enum class BankFailure {
    /** The assets have no `manifest.json`; the build refuses to package that. */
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
