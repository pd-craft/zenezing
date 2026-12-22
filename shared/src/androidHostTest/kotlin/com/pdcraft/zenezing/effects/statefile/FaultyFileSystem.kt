package com.pdcraft.zenezing.effects.statefile

import com.pdcraft.zenezing.services.statefile.impl.FileReadResult
import com.pdcraft.zenezing.services.statefile.impl.JvmStateFileSystem
import com.pdcraft.zenezing.services.statefile.impl.StateFileSystem
import java.io.File

/** Thrown out of a file step: the process ended there. */
internal class ProcessEnded : Error()

/** What happens at the fault point. */
internal enum class Fault {
    /** This step fails once. */
    Fails,

    /** This step and all later ones fail (a full disk). */
    FailsFromHere,

    /** The process ends. */
    Ends,

    /** This step fails, and the process ends at the next one. */
    FailsThenEnds,
}

/**
 * The real files of [directory], with every moment of a write that something can go wrong at as a numbered point: [points] names the ones
 * passed since [arm]. A step that failed leaves on the disk what it had done until then. A new call of the seam is a point only once it is
 * overridden here, which the compiler asks for; a step added inside a call of [JvmStateFileSystem] needs its point added by hand.
 */
internal class FaultyFileSystem(private val directory: File) : StateFileSystem {
    private val real = JvmStateFileSystem(directory)
    private var fault: Fault? = null
    private var faultAt = 0
    private var ended = false

    val points = ArrayList<String>()

    /** Called at each point, before anything fails there. */
    var onPoint: (String) -> Unit = {}

    /** From now on [fault] happens at point [at]; null = nothing does. */
    fun arm(fault: Fault?, at: Int = 0) {
        this.fault = fault
        faultAt = at
        points.clear()
    }

    /** Why the step fails at the point [name], null = it goes on. */
    private fun point(name: String, canFail: Boolean = true): String? {
        if (ended) throw ProcessEnded()
        val index = points.size
        points.add(name)
        onPoint(name)
        val ends =
            when (fault) {
                Fault.Ends -> index == faultAt
                Fault.FailsThenEnds -> index == faultAt + 1
                Fault.Fails, Fault.FailsFromHere, null -> false
            }
        if (ends) {
            ended = true
            throw ProcessEnded()
        }
        val fails =
            when (fault) {
                Fault.Fails, Fault.FailsThenEnds -> index == faultAt
                Fault.FailsFromHere -> index >= faultAt
                Fault.Ends, null -> false
            }
        return if (fails && canFail) "ZENEZING test: $name" else null
    }

    override fun read(name: String, maxBytes: Int): FileReadResult = real.read(name, maxBytes)

    override fun write(name: String, bytes: ByteArray): String? {
        // Only for the fault: without one the real file system makes the file.
        fun leave(written: ByteArray) {
            if (fault != null) File(directory, name).writeBytes(written)
        }
        return point("create $name")
            ?: leave(ByteArray(0)).let { point("write $name") }
            ?: leave(bytes.copyOf(bytes.size / 2)).let { point("write the second half of $name") }
            ?: leave(bytes).let { point("sync $name") }
            ?: real.write(name, bytes)
    }

    override fun rename(from: String, to: String): String? {
        val failure = point("rename $from to $to") ?: real.rename(from, to)
        // A rename that was done does not fail any more, but the process may end right after it.
        if (failure == null) point("renamed $from to $to", canFail = false)
        return failure
    }

    override fun delete(name: String) {
        point("delete $name", canFail = false)
        real.delete(name)
    }
}
