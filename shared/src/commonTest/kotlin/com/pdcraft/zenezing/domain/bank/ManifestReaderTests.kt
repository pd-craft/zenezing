package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@Suppress("FunctionName")
class ManifestReaderTests {
    private val three = TestBank("three")
    private val two = TestBank("two", twoLayers = true)
    private val valid = manifestJson(three, two)

    private fun parsed(text: String): List<BankDefinition> = assertIs<ManifestParse.Parsed>(parseManifest(text)).banks

    private fun assertInvalid(text: String) {
        assertIs<ManifestParse.Invalid>(parseManifest(text), text.take(MESSAGE_CHARS))
    }

    /** [valid] with the first [old] replaced; fails when it is not there, so a test never passes on an unchanged manifest. */
    private fun changed(old: String, new: String): String {
        val at = valid.indexOf(old)
        check(at >= 0) { "$old not in the manifest" }
        return valid.replaceRange(at, at + old.length, new)
    }

    /** [valid] with every [old] replaced (a shared file's uses must agree on their trims); fails when it is not there. */
    private fun changedEverywhere(old: String, new: String): String {
        check(old in valid) { "$old not in the manifest" }
        return valid.replace(old, new)
    }

    @Test
    fun Manifest_ParsesBanksPadsAndLayers() {
        val banks = parsed(valid)
        assertEquals(listOf(BankId("three"), BankId("two")), banks.map { it.id })
        val pad3 = banks[0].pads[3]
        assertEquals(63, pad3.midi)
        assertEquals(
            SampleClip(
                "three/n62-loud.wav",
                62,
                1f,
                48000,
                16,
                1,
                100 + 62 * 4,
                startTrimMs = 1.0,
                endTrimMs = 0.5,
                gainDb = 0f,
            ),
            pad3.loud,
        )
        assertEquals("three/n62-medium.wav", pad3.medium?.file)
        assertEquals(2f, pad3.soft.gain)
        assertNull(banks[1].pads[0].medium)
    }

    @Test
    fun Manifest_PadsTakeTheirGridIndexNotTheirListPosition() {
        val first = "{\"index\":0,"
        val last = "{\"index\":8,"
        val swapped = valid.replaceFirst(first, "{\"index\":#,").replaceFirst(last, first).replaceFirst("{\"index\":#,", last)
        val pads = parsed(swapped)[0].pads
        assertEquals(68, pads[0].midi)
        assertEquals(60, pads[8].midi)
    }

    @Test
    fun Manifest_SkipsUnknownKeys() {
        assertEquals(2, parsed(changed(""""padOrder":""", """"later":[1,{"a":null}],"padOrder":""" )).size)
    }

    @Test
    fun Manifest_RejectsAnotherVersion() {
        assertInvalid(manifestJson(three, version = MANIFEST_VERSION + 1))
        assertInvalid(changed("\"version\":2,", ""))
    }

    @Test
    fun Manifest_RefusesVersion1() {
        // Version 1 had no trims and no gainDb; the build always writes version 2.
        assertInvalid(manifestJson(three, version = 1))
    }

    @Test
    fun Manifest_ReadsTrimsAndGainDb() {
        val text =
            changedEverywhere(
                """"startTrimMs":1.0,"endTrimMs":0.5,"gainDb":0.0""",
                """"startTrimMs":6.67,"endTrimMs":0,"gainDb":-3.5""",
            )
        val loud = parsed(text)[0].pads[0].loud
        assertEquals(6.67, loud.startTrimMs)
        assertEquals(0.0, loud.endTrimMs)
        assertEquals(-3.5f, loud.gainDb)
    }

    @Test
    fun Manifest_RejectsMissingOrBadTrimsAndGainDb() {
        assertInvalid(changed("\"startTrimMs\":1.0,", ""))
        assertInvalid(changed("\"endTrimMs\":0.5,", ""))
        assertInvalid(changed("\"gainDb\":0.0,", ""))
        assertInvalid(changed("\"startTrimMs\":1.0", "\"startTrimMs\":-1"))
        assertInvalid(changed("\"endTrimMs\":0.5", "\"endTrimMs\":-0.5"))
        assertInvalid(changed(""""startTrimMs":1.0,""", """"startTrimMs":"1","""))
        // 10^50 overflows a Float; 10^-50 is 0: neither is a gain.
        assertInvalid(changed("\"gainDb\":0.0", "\"gainDb\":1000"))
        assertInvalid(changed("\"gainDb\":0.0", "\"gainDb\":-1000"))
    }

    @Test
    fun Manifest_RejectsTrimsThatLeaveNoFrame() {
        // Pad 0 loud, the shortest file: 340 frames at 48 kHz; 4 ms = 192 frames, 3.0625 ms = 147,
        // 3.0834 ms = 148.003 → 148, 7.1 ms = 340.8 → 341.
        val trims = """"startTrimMs":1.0,"endTrimMs":0.5"""
        val oneFrameLeft = parsed(changedEverywhere(trims, """"startTrimMs":4,"endTrimMs":3.0625"""))[0].pads[0].loud
        assertEquals(ClipTrim(startTrimFrames = 192, endTrimFrames = 147), trimFrames(oneFrameLeft))
        assertInvalid(changedEverywhere(trims, """"startTrimMs":4,"endTrimMs":3.0834"""))
        assertInvalid(changedEverywhere(trims, """"startTrimMs":7.1,"endTrimMs":0"""))
    }

    @Test
    fun Manifest_RejectsASharedFileWithTwoTrims() {
        // Pads 0 and 1 share n60-loud; give pad 1's use another start trim.
        val pad1 = valid.indexOf("{\"index\":1,")
        val trim = "\"startTrimMs\":1.0"
        val at = valid.indexOf(trim, pad1)
        assertInvalid(valid.replaceRange(at, at + trim.length, "\"startTrimMs\":2.0"))
    }

    @Test
    fun Manifest_RejectsBrokenJson() {
        assertInvalid(valid.dropLast(1))
        assertInvalid("$valid x")
        assertInvalid("[]")
        assertInvalid("")
    }

    @Test
    fun Manifest_RejectsAWrongPadSet() {
        assertInvalid(changed("{\"index\":8,", "{\"index\":7,")) // pad 7 twice, pad 8 missing
        assertInvalid(changed("{\"index\":8,", "{\"index\":9,"))
        // Without pad 3 the indices are not 0 to count − 1 (8 is past the 8 pads): its object ends with its last layer's, the
        // layers' and its own brace.
        val fourth = valid.indexOf(",{\"index\":3,")
        assertInvalid(valid.removeRange(fourth, valid.indexOf("}}}", fourth) + 3))
    }

    // 1 to 36 pads load in index order; none, or 37, reject the manifest. Existing 9-pad manifests load unchanged.
    @Test
    fun Manifest_PadCountsOneToThirtySix() {
        val banks = parsed(manifestJson(TestBank("one", padCount = 1), TestBank("full", padCount = 36)))
        assertEquals(listOf(1, 36), banks.map { it.pads.size })
        assertEquals(TestBank.BASE_MIDI + 35, banks[1].pads[35].midi)
        assertInvalid(manifestJson(TestBank("over", padCount = 37)))
        assertInvalid(manifestJson(TestBank("none", padCount = 0)))
        assertEquals(9, parsed(valid)[0].pads.size)
    }

    // "pitched" is optional (absent: true); anything but true or false rejects the manifest.
    @Test
    fun Manifest_PitchedFlag() {
        val banks = parsed(manifestJson(TestBank("tuned"), TestBank("kit", pitched = false), TestBank("said", pitched = true)))
        assertEquals(listOf(true, false, true), banks.map { it.pitched })
        assertInvalid(manifestJson(TestBank("kit", pitched = false)).replace(""""pitched":false""", """"pitched":"no""""))
    }

    @Test
    fun Manifest_RejectsAMissingLoudOrSoftLayer() {
        assertInvalid(changed("\"loud\":", "\"lowd\":"))
        assertInvalid(changed("\"soft\":", "\"sofft\":"))
    }

    @Test
    fun Manifest_RejectsAShiftThatIsNotTheNoteDifference() {
        // Pad 1 sounds 61 from a 60 recording: shift 1.
        assertInvalid(changed(""""recordedMidi":60,"shift":1""", """"recordedMidi":60,"shift":2"""))
    }

    @Test
    fun Manifest_RejectsBadLayerFacts() {
        assertInvalid(changed("\"gain\":1.0", "\"gain\":0"))
        assertInvalid(changed("\"bits\":16", "\"bits\":8"))
        assertInvalid(changed("\"channels\":1", "\"channels\":3"))
        assertInvalid(changed(""""format":"pcm",""", """"format":"float","""))
        assertInvalid(changed("\"sampleRate\":48000", "\"sampleRate\":48000.5"))
        assertInvalid(changed("\"midi\":60", "\"midi\":128"))
        assertInvalid(changed(""""file":"three/n60-loud.wav",""", """"file":"","""))
    }

    @Test
    fun Manifest_RejectsASharedFileWithTwoSetsOfFacts() {
        // Pads 0 and 1 share n60-loud; give pad 1's use another frame count.
        val pad1 = valid.indexOf("{\"index\":1,")
        val frames = "\"frames\":${100 + 60 * 4}"
        val at = valid.indexOf(frames, pad1)
        assertInvalid(valid.replaceRange(at, at + frames.length, "\"frames\":7"))
    }

    @Test
    fun Manifest_RejectsABlankBankId() {
        for (id in listOf("", " ")) assertInvalid(manifestJson(TestBank(id, twoLayers = true)))
    }

    @Test
    fun Manifest_RejectsATwiceUsedBankId() {
        assertInvalid(manifestJson(three, TestBank("three", twoLayers = true)))
    }

    @Test
    @Suppress("StringShouldBeRawString") // Intentionally tests JSON escape sequences and unescaped newline rejection.
    fun Json_ReadsEscapesAndNesting() {
        val json = assertIs<JsonParse.Parsed>(parseJson(" {\"a\\n\\u0041\":[true,false,null,-1.5e2,\"\\\"\"],\"b\":{}} ")).value
        val fields = assertIs<Json.Obj>(json).fields
        assertEquals(listOf("a\nA", "b"), fields.keys.toList())
        assertEquals(
            Json.Arr(listOf(Json.Bool(true), Json.Bool(false), Json.Null, Json.Num(-150.0), Json.Str("\""))),
            fields["a\nA"],
        )
        assertIs<JsonParse.Invalid>(parseJson("""{"a":1,"a":2}"""))
        assertIs<JsonParse.Invalid>(parseJson("[1,]"))
        assertIs<JsonParse.Invalid>(parseJson("+1"))
        assertIs<JsonParse.Invalid>(parseJson("\"a\nb\""))
    }

    private companion object {
        const val MESSAGE_CHARS = 80
    }
}
