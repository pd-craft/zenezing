package com.dpcraft.zenezing.domain.bank

/** A sample bank's manifest id (a key: the UI maps it to its name resource). */
@JvmInline
value class BankId(val value: String)

/** The POC sample bank keys; [FIRST_BANK] is active on first start. */
val FIRST_BANK = BankId("mid-handpan")
val BANK_SAPE = BankId("sape")
val BANK_ELECTRO_FLUTE = BankId("electro-flute")
