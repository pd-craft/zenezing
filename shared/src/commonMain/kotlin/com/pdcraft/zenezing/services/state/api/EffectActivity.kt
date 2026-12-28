package com.pdcraft.zenezing.services.state.api

import com.pdcraft.zenezing.domain.catalogue.Effect
import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.RowSwitch
import com.pdcraft.zenezing.domain.catalogue.isOffAtMax

/** The one on/off rule of an effect: on while a row of it with an off value has its base away from it, unless a gate row sits at it. */
// Reads the base only: modulation never switches an effect.
fun isEffectOn(state: State, effect: Effect): Boolean {
    var away = false
    for (index in 0 until state.rows.size) {
        val row = state.rows[index]
        val switch = row.switch
        if (row.effect == effect && switch is RowSwitch.OffAt) {
            val rowAway = state.base(ParameterId(index)) != switch.neutral
            if (row.gate) {
                if (!rowAway) return false
            } else if (rowAway) {
                away = true
            }
        }
    }
    return away
}

/** True while a row of the effect with an Off top end sits below it. */
fun anyAwayFromOff(state: State, effect: Effect): Boolean {
    for (index in 0 until state.rows.size) {
        val row = state.rows[index]
        if (row.effect == effect && row.offAtMax && !row.isOffAtMax(state.base(ParameterId(index)))) return true
    }
    return false
}
