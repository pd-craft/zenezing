package com.pdcraft.zenezing.domain.bank

import com.pdcraft.zenezing.domain.json.Json
import com.pdcraft.zenezing.domain.json.JsonParse
import com.pdcraft.zenezing.domain.json.parseJson
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertSame

@Suppress("FunctionName")
class ManifestReaderTests {
    private val three = TestBank("three")
    private val two = TestBank("two", twoLayers = true)
    private val valid = manifestJson(three, two)

    private fun parsed(text: String): List<BankDefinition> = assertIs<ManifestParse.Parsed>(parseManifest(text)).banks

    /** [text] is refused with exactly [reason]: the reader names the first fault it finds, so each case pins the text and the order. */
    private fun assertRefused(text: String, reason: String) {
        assertEquals(ManifestParse.Invalid(reason), parseManifest(text))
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
        assertEquals("three/n62-medium.wav", pad3.medium.file)
        assertEquals(2f, pad3.soft.gain)
        // A two-layer pad has no medium layer: its medium is its soft clip, the same clip at every use.
        assertSame(banks[1].pads[0].soft, banks[1].pads[0].medium)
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
    fun Manifest_RefusesTextThatIsNotAnObjectOrJson() {
        assertRefused("[]", "not an object")
        assertRefused("[] x", "not JSON: text after the value at 3")
        assertRefused("", "not JSON: end of text at 0")
        assertRefused("{\"version\":2", "not JSON: end of text in an object at 12")
        assertRefused(valid.dropLast(1), "not JSON: end of text in an object at ${valid.length - 1}")
    }

    @Test
    fun Manifest_ChecksTheVersionBeforeTheBanks() {
        assertRefused("""{"banks":[]}""", "no version")
        assertRefused("""{"version":"2","banks":[]}""", "no version")
        assertRefused("""{"version":1,"banks":[]}""", "version 1, expected 2")
        assertRefused(changed("\"version\":2,", ""), "no version")
    }

    @Test
    fun Manifest_RejectsAnotherVersion() {
        assertRefused(manifestJson(three, version = MANIFEST_VERSION + 1), "version 3, expected 2")
    }

    @Test
    fun Manifest_RefusesVersion1() {
        // Version 1 had no trims and no gainDb; the build always writes version 2.
        assertRefused(manifestJson(three, version = 1), "version 1, expected 2")
    }

    @Test
    fun Manifest_RefusesNoBanksOrANonListOfBanks() {
        assertRefused("""{"version":2}""", "no banks")
        assertRefused("""{"version":2,"banks":[]}""", "no banks")
        assertRefused("""{"version":2,"banks":{}}""", "no banks")
        assertRefused("""{"version":2,"banks":[1]}""", "a bank is not an object")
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
        assertRefused(changed("\"startTrimMs\":1.0,", ""), "bank three pad 0: layer loud")
        assertRefused(changed("\"endTrimMs\":0.5,", ""), "bank three pad 0: layer loud")
        assertRefused(changed("\"gainDb\":0.0,", ""), "bank three pad 0: layer loud")
        assertRefused(
            changed("\"startTrimMs\":1.0", "\"startTrimMs\":-1"),
            "bank three: three/n60-loud.wav trims -1.0 + 0.5 ms out of range",
        )
        assertRefused(changed("\"endTrimMs\":0.5", "\"endTrimMs\":-0.5"), "bank three: three/n60-loud.wav trims 1.0 + -0.5 ms out of range")
        assertRefused(changed(""""startTrimMs":1.0,""", """"startTrimMs":"1","""), "bank three pad 0: layer loud")
        // 10^50 overflows a Float; 10^-50 is 0: neither is a gain.
        assertRefused(changed("\"gainDb\":0.0", "\"gainDb\":1000"), "bank three pad 0: layer loud")
        assertRefused(changed("\"gainDb\":0.0", "\"gainDb\":-1000"), "bank three pad 0: layer loud")
    }

    @Test
    fun Manifest_RejectsTrimsThatLeaveNoFrame() {
        // Pad 0 loud, the shortest file: 340 frames at 48 kHz; 4 ms = 192 frames, 3.0625 ms = 147,
        // 3.0834 ms = 148.003 → 148, 7.1 ms = 340.8 → 341.
        val trims = """"startTrimMs":1.0,"endTrimMs":0.5"""
        val oneFrameLeft = parsed(changedEverywhere(trims, """"startTrimMs":4,"endTrimMs":3.0625"""))[0].pads[0].loud
        assertEquals(TrimFrames.Trimmed(startTrimFrames = 192, endTrimFrames = 147), trimFrames(oneFrameLeft))
        assertRefused(
            changedEverywhere(trims, """"startTrimMs":4,"endTrimMs":3.0834"""),
            "bank three: three/n60-loud.wav trims 4.0 + 3.0834 ms out of range",
        )
        assertRefused(
            changedEverywhere(trims, """"startTrimMs":7.1,"endTrimMs":0"""),
            "bank three: three/n60-loud.wav trims 7.1 + 0.0 ms out of range",
        )
    }

    @Test
    fun Manifest_PadFaultsComeBeforeTrimFaults() {
        // The trim of pad 0 loud is out of range, but pad 0 soft is broken: the pads are read first.
        val text = changed("\"startTrimMs\":1.0", "\"startTrimMs\":-1").replaceFirst("\"soft\":", "\"sofft\":")
        assertRefused(text, "bank three pad 0: layer soft")
    }

    @Test
    fun Manifest_RejectsASharedFileWithTwoTrims() {
        // Pads 0 and 1 share n60-loud; give pad 1's use another start trim.
        val pad1 = valid.indexOf("{\"index\":1,")
        val trim = "\"startTrimMs\":1.0"
        val at = valid.indexOf(trim, pad1)
        assertRefused(
            valid.replaceRange(at, at + trim.length, "\"startTrimMs\":2.0"),
            "bank three: three/n60-loud.wav with two sets of facts",
        )
    }

    @Test
    fun Manifest_RejectsAWrongPadSet() {
        assertRefused(changed("{\"index\":8,", "{\"index\":7,"), "bank three: pad 7 twice") // pad 7 twice, pad 8 missing
        assertRefused(changed("{\"index\":8,", "{\"index\":9,"), "bank three: a pad index")
        // Without pad 3 the indices are not 0 to count − 1 (8 is past the 8 pads): its object ends with its last layer's, the
        // layers' and its own brace.
        val fourth = valid.indexOf(",{\"index\":3,")
        assertRefused(valid.removeRange(fourth, valid.indexOf("}}}", fourth) + 3), "bank three: a pad index")
    }

    @Test
    fun Manifest_RejectsPadsThatAreNotObjectsOrHaveNoIndexOrMidi() {
        assertRefused(changed("\"pads\":[", "\"pads\":[1,"), "bank three: a pad is not an object")
        assertRefused(changed("""{"index":0,""", """{"index":"0","""), "bank three: a pad index")
        assertRefused(changed("\"midi\":60", "\"midi\":128"), "bank three pad 0: midi")
    }

    @Test
    fun Manifest_PadFaultsComeInTheOrderOfTheirChecks() {
        // A duplicate index is named before its pad's midi; a bad index before both.
        val twice = changed("{\"index\":8,", "{\"index\":7,").replaceFirst("\"midi\":68", "\"midi\":128")
        assertRefused(twice, "bank three: pad 7 twice")
        val badIndex = changed("{\"index\":8,", "{\"index\":9,").replaceFirst("\"midi\":68", "\"midi\":128")
        assertRefused(badIndex, "bank three: a pad index")
        // The midi is named before the layers.
        val midiAndLayers = changed("\"midi\":60", "\"midi\":128").replaceFirst("\"layers\":{", "\"layerz\":{")
        assertRefused(midiAndLayers, "bank three pad 0: midi")
    }

    @Test
    fun Manifest_RejectsAPadWithoutLayers() {
        assertRefused(changed("\"layers\":{", "\"layerz\":{"), "bank three pad 0: no layers")
    }

    // 1 to 36 pads load in index order; none, or 37, reject the manifest. Existing 9-pad manifests load unchanged.
    @Test
    fun Manifest_PadCountsOneToThirtySix() {
        val banks = parsed(manifestJson(TestBank("one", padCount = 1), TestBank("full", padCount = 36)))
        assertEquals(listOf(1, 36), banks.map { it.pads.size })
        assertEquals(TestBank.BASE_MIDI + 35, banks[1].pads[35].midi)
        assertRefused(manifestJson(TestBank("over", padCount = 37)), "bank over: 37 pads, expected 1 to 36")
        assertRefused(manifestJson(TestBank("none", padCount = 0)), "bank none: 0 pads, expected 1 to 36")
        assertEquals(9, parsed(valid)[0].pads.size)
    }

    // "pitched" is optional (absent: true); anything but true or false rejects the manifest.
    @Test
    fun Manifest_PitchedFlag() {
        val banks = parsed(manifestJson(TestBank("tuned"), TestBank("kit", pitched = false), TestBank("said", pitched = true)))
        assertEquals(listOf(true, false, true), banks.map { it.pitched })
        val kit = manifestJson(TestBank("kit", pitched = false))
        assertRefused(kit.replace(""""pitched":false""", """"pitched":"no""""), "bank kit: pitched is not true or false")
        assertRefused(kit.replace(""""pitched":false""", """"pitched":null"""), "bank kit: pitched is not true or false")
    }

    @Test
    fun Manifest_RejectsABankWithoutPadsOrWithAnotherFault() {
        assertRefused(changed(""""pads":[""", """"pads2":["""), "bank three: no pads")
        // The pads are read before "pitched": a bank with both faults names the pads.
        val kit = manifestJson(TestBank("kit", pitched = false)).replace(""""pitched":false""", """"pitched":"no"""")
        assertRefused(kit.replace(""""pads":[""", """"pads2":["""), "bank kit: no pads")
    }

    @Test
    fun Manifest_RejectsAMissingLoudOrSoftLayer() {
        assertRefused(changed("\"loud\":", "\"lowd\":"), "bank three pad 0: layer loud")
        assertRefused(changed("\"soft\":", "\"sofft\":"), "bank three pad 0: layer soft")
        // Loud is checked before soft.
        assertRefused(changed("\"loud\":", "\"lowd\":").replaceFirst("\"soft\":", "\"sofft\":"), "bank three pad 0: layer loud")
    }

    @Test
    fun Manifest_RejectsAMediumLayerThatIsPresentButBroken() {
        // "medium" is optional; present but not an object (a number, or null) it is refused, not read as absent.
        assertRefused(changed(""""medium":""", """"medium":3,"m":"""), "bank three pad 0: layer medium")
        assertRefused(changed(""""medium":""", """"medium":null,"m":"""), "bank three pad 0: layer medium")
        // So is one that is an object but breaks a layer's rule.
        val noFile = changed(""""medium":{"file":"three/n60-medium.wav",""", """"medium":{"file":"",""")
        assertRefused(noFile, "bank three pad 0: layer medium")
        // Soft is checked before medium.
        val softBroken = changed(""""medium":""", """"medium":3,"m":""").replaceFirst("\"soft\":", "\"sofft\":")
        assertRefused(softBroken, "bank three pad 0: layer soft")
    }

    @Test
    fun Manifest_RejectsAShiftThatIsNotTheNoteDifference() {
        // Pad 1 sounds 61 from a 60 recording: shift 1.
        assertRefused(changed(""""recordedMidi":60,"shift":1""", """"recordedMidi":60,"shift":2"""), "bank three pad 1: layer loud")
    }

    @Test
    fun Manifest_RejectsBadLayerFacts() {
        assertRefused(changed("\"gain\":1.0", "\"gain\":0"), "bank three pad 0: layer loud")
        assertRefused(changed("\"bits\":16", "\"bits\":8"), "bank three pad 0: layer loud")
        assertRefused(changed("\"channels\":1", "\"channels\":3"), "bank three pad 0: layer loud")
        assertRefused(changed(""""format":"pcm",""", """"format":"float","""), "bank three pad 0: layer loud")
        assertRefused(changed("\"sampleRate\":48000", "\"sampleRate\":48000.5"), "bank three pad 0: layer loud")
        assertRefused(changed(""""file":"three/n60-loud.wav",""", """"file":"","""), "bank three pad 0: layer loud")
    }

    @Test
    fun Manifest_RejectsASharedFileWithTwoSetsOfFacts() {
        // Pads 0 and 1 share n60-loud; give pad 1's use another frame count.
        val pad1 = valid.indexOf("{\"index\":1,")
        val frames = "\"frames\":${100 + 60 * 4}"
        val at = valid.indexOf(frames, pad1)
        assertRefused(valid.replaceRange(at, at + frames.length, "\"frames\":7"), "bank three: three/n60-loud.wav with two sets of facts")
    }

    @Test
    fun Manifest_RejectsABlankBankId() {
        for (id in listOf("", " ")) assertRefused(manifestJson(TestBank(id, twoLayers = true)), "a bank without an id")
        assertRefused(changed("""{"id":"three",""", """{"id":3,"""), "a bank without an id")
        // The id is read before the pads.
        assertRefused(manifestJson(TestBank("", twoLayers = true)).replace(""""pads":[""", """"pads2":["""), "a bank without an id")
    }

    @Test
    fun Manifest_RejectsATwiceUsedBankId() {
        assertRefused(manifestJson(three, TestBank("three", twoLayers = true)), "bank three twice")
        // A repeated bank is named only once its own pads are read: its own fault comes first.
        assertRefused(
            manifestJson(three, TestBank("three", twoLayers = true, padCount = 37)),
            "bank three: 37 pads, expected 1 to 36",
        )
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
}
