package com.pdcraft.zenezing.domain.touch

import kotlin.jvm.JvmInline

/** A pad of the grid ([PadConfig]), row-major from the top-left; unboxed on the note path as long as it stays non-null. */
@JvmInline
value class PadIndex(val value: Int)
