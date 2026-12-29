package com.pdcraft.zenezing.domain.bank

import kotlin.jvm.JvmInline

/** A sample bank's manifest id (a key: the UI maps it to its name resource). */
@JvmInline
value class BankId(val value: String) {
    init {
        require(value.isNotBlank()) { "BankId must not be blank" }
    }
}

/** The sample bank keys (VSCO 2 CE and VCSL); [FIRST_BANK] is active on first start. */
val BANK_PIANO = BankId("piano")
val BANK_XYLOPHONE = BankId("xylophone")
val BANK_TUBULAR_BELLS = BankId("tubular-bells")
val BANK_HAND_CHIMES = BankId("hand-chimes")
val BANK_TUBULAR_GLOCKENSPIEL = BankId("tubular-glockenspiel")
val BANK_KIT_BELLS = BankId("kit-bells")
val BANK_RECORDER = BankId("recorder")
val BANK_HARMONICA = BankId("harmonica")
val BANK_SAXELLO = BankId("saxello")
val BANK_DAN_TRANH = BankId("dan-tranh")
val BANK_STRUMSTICK = BankId("strumstick")
val BANK_CELLO = BankId("cello")
val BANK_TROMBONE = BankId("trombone")
val BANK_KIT_FUN = BankId("kit-fun")

// Declared after the bank it names: top-level vals initialise in file order.
val FIRST_BANK = BANK_TUBULAR_GLOCKENSPIEL
