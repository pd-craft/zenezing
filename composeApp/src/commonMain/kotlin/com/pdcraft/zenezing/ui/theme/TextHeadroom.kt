package com.pdcraft.zenezing.ui.theme

import kotlin.math.ceil

/** Text length headroom, an owner decision: layouts fit text this many times the English length (other languages run longer). */
private const val TEXT_HEADROOM = 1.4f

/** [text] lengthened to [TEXT_HEADROOM] × its length by repeating its own characters. */
internal fun atHeadroom(text: String): String {
    if (text.isEmpty()) return text
    val target = ceil(text.length * TEXT_HEADROOM).toInt()
    val long = StringBuilder(text)
    while (long.length < target) long.append(text[long.length % text.length])
    return long.toString()
}
