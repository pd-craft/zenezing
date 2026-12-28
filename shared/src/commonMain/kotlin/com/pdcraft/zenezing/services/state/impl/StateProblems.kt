package com.pdcraft.zenezing.services.state.impl

import com.pdcraft.zenezing.domain.catalogue.ParameterId
import com.pdcraft.zenezing.domain.catalogue.ParameterRow
import com.pdcraft.zenezing.domain.catalogue.RowSaved
import com.pdcraft.zenezing.domain.catalogue.isValue
import com.pdcraft.zenezing.domain.gesture.GestureMath
import com.pdcraft.zenezing.domain.presets.PresetLibrary
import com.pdcraft.zenezing.services.state.api.BankState
import com.pdcraft.zenezing.services.state.api.EngineBank
import com.pdcraft.zenezing.services.state.api.GestureState
import com.pdcraft.zenezing.services.state.api.Lane
import com.pdcraft.zenezing.services.state.api.Sounds
import com.pdcraft.zenezing.services.state.api.State
import com.pdcraft.zenezing.services.state.api.demoMayPlay
import com.pdcraft.zenezing.services.state.api.isShownBy
import kotlin.math.abs

/** What is wrong in [state] that its types let through, one line each; empty when it is valid. Debug builds and tests only. */
// A slice shared with the start state is skipped below: the start state is valid.
internal fun stateProblems(state: State): List<String> = stateProblems(state, before = State.initial(state.rows))

/**
 * The same for a [state] made from the valid state [before]: only what changed since is checked (by reference). [Store] runs it on every
 * applied action.
 */
// A new State field gets its check here, a limit in its type, or a written reason why it needs none (StateProblemsTests asks for one).
internal fun stateProblems(state: State, before: State): List<String> {
    val problems = ArrayList<String>()
    val sounds = state.presets.sounds
    val soundsChanged = sounds !== before.presets.sounds
    if (!state.sharesValues(before)) addValueProblems(state, problems)
    if (state.layers !== before.layers && state.layers.distinct().size != state.layers.size) {
        problems.add("layer open twice: ${state.layers}")
    }
    if (soundsChanged && sounds is Sounds.Loaded) {
        addSoundProblems(sounds.library, state.rows, problems)
        addSoundProblems(sounds.factory, state.rows, problems)
    }
    if (soundsChanged || state.bank !== before.bank || state.engineBank !== before.engineBank) addBankProblems(state, problems)
    if (state.gesture !== before.gesture) addGestureProblems(state.gesture, problems)
    addPlayScreenProblems(state, problems)
    return problems
}

private fun addPlayScreenProblems(state: State, problems: MutableList<String>) {
    if (!state.playView.isShownBy(state.settings)) problems.add("${state.playView} on screen, but the settings hide it")
    if (state.demoPlaying && !demoMayPlay(state)) problems.add("a demo plays without the bare Stage, its layout or a playing bank")
}

private fun addValueProblems(state: State, problems: MutableList<String>) {
    for (index in state.rows.indices) {
        val row = state.rows[index]
        val base = state.base(ParameterId(index))
        val parked = state.lastOn(ParameterId(index))
        if (!row.isValue(base)) problems.add("${row.key}: $base is no value of the row")
        // NaN = nothing parked.
        if (!parked.isNaN() && !row.isValue(parked)) problems.add("${row.key}: parked $parked is no value of the row")
    }
}

private fun addSoundProblems(library: PresetLibrary, rows: List<ParameterRow>, problems: MutableList<String>) {
    val soundRows = rows.filter { it.saved == RowSaved.Sound }.associateBy { it.key }
    for (sound in library.presets) {
        for ((key, value) in sound.rows) {
            if (soundRows[key]?.isValue(value) != true) problems.add("Sound ${sound.id.value}: $key = $value is no value of a Sound's row")
        }
    }
}

private fun addBankProblems(state: State, problems: MutableList<String>) {
    val bank = state.bank
    val sounds = state.presets.sounds
    if (sounds is Sounds.Loaded) {
        val ofSound = sounds.library.activePreset().bank
        if (bank !is BankState.Requested || bank.bankId != ofSound) {
            val inForce = if (bank is BankState.Requested) bank.bankId.value else "none"
            problems.add("the playing Sound's bank is ${ofSound.value}, in force is $inForce")
        }
    }
    if (bank is BankState.Ready) {
        val engine = state.engineBank
        if (engine !is EngineBank.Playing || engine.definition.id != bank.bankId) {
            val playing = if (engine is EngineBank.Playing) engine.definition.id.value else "none"
            problems.add("bank ${bank.bankId.value} is ready, the engine plays $playing")
        }
    }
}

private fun addGestureProblems(gesture: GestureState, problems: MutableList<String>) {
    when (gesture) {
        is GestureState.Touching -> {
            val finger = gesture.finger
            if (!finger.hitXDp.isFinite() || !finger.hitYDp.isFinite()) problems.add("the gesture's hit point is not finite: $finger")
            if (!isTravel(gesture.x) || !isTravel(gesture.y)) problems.add("gesture travel out of range: ${gesture.x}, ${gesture.y}")
        }
        is GestureState.Released -> {
            if (!isLane(gesture.laneX)) problems.add("X lane out of range: ${gesture.laneX}")
            if (!isLane(gesture.laneY)) problems.add("Y lane out of range: ${gesture.laneY}")
        }
    }
}

private fun isLane(lane: Lane): Boolean = isTravel(lane.value) && (lane !is Lane.Gliding || isTravel(lane.from))

// False for NaN.
private fun isTravel(value: Float): Boolean = abs(value) <= GestureMath.FULL_TRAVEL
