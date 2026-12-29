package com.pdcraft.zenezing.effects.audio

// The `ZENEZING bank:` log lines (tag ZENEZING, every build), read by the latency take tools and the owner, so their words, keys and
// order are a format; a reader skips keys it does not know. Lines:
//   ZENEZING bank: ready id=<bank id> clips=<count> bytes=<bytes>
//     the bank is in the engine and hits play it (audio sink); clips = the bank's clips, bytes = all clip memory the engine holds now
//   ZENEZING bank: failed id=<bank id> reason=<BankFailure name> clips=<count>
//     the engine refused the bank or one of its calls threw (audio sink); clips = the clips offered to it before that, those it
//     refused included
//   ZENEZING bank: failed id=<bank id> reason=<BankFailure name> <detail>
//     the loader could not read or check the bank (bank loader); detail = free text for people (a file name, a header found)
//   ZENEZING bank: retire refused clips=<count>
//     the engine's command queue was full: that many clips stay in the engine until a later start or resume of the output retires
//     them (audio sink)
//   ZENEZING bank: layout id=<bank id> layout=<PadLayoutMode wire key> set=<true|false>
//     a pad layout switch, or the resend after refused commands, remapped the bank in the engine over its registered clips (audio
//     sink); set=false: the engine's command queue was full and the old mapping still plays

/** Where the bank loader and the audio sink write their `ZENEZING bank:` lines (logcat on Android). Any thread. */
fun interface BankLog {
    fun write(line: String)
}
