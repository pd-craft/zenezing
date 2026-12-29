package com.pdcraft.zenezing.domain.catalogue

import kotlin.jvm.JvmInline

/** A row's index in its row list: the parameter's store id, valid only for that list and never persisted (keys are). */
@JvmInline
value class ParameterId(val index: Int)
