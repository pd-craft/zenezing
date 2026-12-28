package com.pdcraft.zenezing.domain.demo

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

@Suppress("FunctionName")
class DemoTakeTests {
    private val touchA = "0 0 4 0.5 0.5 400"
    private val touchB = "120 1 6 0.25 0.75 600 100 12.5 -4.0 300 30.0 -8.5"
    private val goodText = takeText(listOf(touchA, touchB))

    // Pads run row by row from the top-left: pad 7 is the bottom row's middle pad.
    private val phone =
        DemoLayout(
            padLeftPx = listOf(0f, 320f, 640f, 0f, 320f, 640f, 0f, 320f, 640f),
            padTopPx = listOf(0f, 0f, 0f, 320f, 320f, 320f, 640f, 640f, 640f),
            padWidthPx = 300f,
            padHeightPx = 300f,
            pxPerDp = 2f,
        )
    private val wide =
        DemoLayout(
            padLeftPx = listOf(10f, 170f, 330f, 10f, 170f, 330f, 10f, 170f, 330f),
            padTopPx = listOf(20f, 20f, 20f, 240f, 240f, 240f, 460f, 460f, 460f),
            padWidthPx = 150f,
            padHeightPx = 200f,
            pxPerDp = 3f,
        )

    private fun takeText(lines: List<String>): String = (listOf("zenezing-demo 1") + lines).joinToString(separator = "\n", postfix = "\n")

    // The good text parses, and the bad one differs from it in one point only.
    private fun assertRefused(good: String, bad: String) {
        assertIs<DemoTakeResult.Playable>(parseDemoTake(good))
        assertEquals(DemoTakeResult.Refused, parseDemoTake(bad))
    }

    @Test
    fun ATakeWithTwoFingersAndASlide_IsWrittenAndReadBackAsItWas() {
        val take =
            DemoTake(
                listOf(
                    DemoTakeTouch(downMs = 0, finger = 0, pad = 4, xFraction = 0.5f, yFraction = 0.5f, holdMs = 400, moves = emptyList()),
                    DemoTakeTouch(
                        downMs = 120,
                        finger = 1,
                        pad = 6,
                        xFraction = 0.25f,
                        yFraction = 0.75f,
                        holdMs = 600,
                        moves = listOf(DemoTakeMove(atMs = 100, xDp = 12.5f, yDp = -4f), DemoTakeMove(atMs = 300, xDp = 30f, yDp = -8.5f)),
                    ),
                ),
            )
        assertEquals(goodText, writeDemoTake(take))
        assertEquals(DemoTakeResult.Playable(take), parseDemoTake(writeDemoTake(take)))
    }

    @Test
    fun AWrongName_IsRefused() = assertRefused(goodText, goodText.replace("zenezing-demo 1", "zenezing-takes 1"))

    @Test
    fun AWrongVersion_IsRefused() = assertRefused(goodText, goodText.replace("zenezing-demo 1", "zenezing-demo 2"))

    @Test
    fun ANoteAfterTheVersion_IsSkipped() {
        val noted = parseDemoTake(goodText.replace("zenezing-demo 1", "zenezing-demo 1 a note 2"))
        assertEquals(parseDemoTake(goodText), noted)
        assertIs<DemoTakeResult.Playable>(noted)
        assertRefused(goodText, goodText.replace("zenezing-demo 1", "zenezing-demo 12"))
    }

    @Test
    fun ABrokenLine_IsRefused() = assertRefused(goodText, takeText(listOf(touchA, touchB.replace(" -8.5", ""))))

    @Test
    fun ANumberThatIsNoPlainDecimal_IsRefused() {
        for (number in listOf("12.5f", "NaN", "Infinity", "0x1p3", "1,5")) {
            assertRefused(goodText, goodText.replace("12.5", number))
        }
    }

    @Test
    fun AWholeNumberTooBigForItsType_IsRefused() {
        assertRefused(goodText, goodText.replace("120 1 6", "120 2147483648 6"))
        assertRefused(goodText, goodText.replace("120 1 6", "9223372036854775808 1 6"))
    }

    @Test
    fun AnEmptyToken_IsRefused() {
        // Two spaces in a row make an empty field and keep the count of fields right, so only the token's own check refuses it.
        assertRefused(goodText, goodText.replace("0 0 4 0.5 0.5 400", "0 0 4 0.5  400"))
        assertRefused(goodText, goodText.replace("300 30.0 -8.5", "300  -8.5"))
        assertRefused(goodText, goodText.replace("120 1 6", "120  6"))
    }

    @Test
    fun ABlankLine_IsRefused() = assertRefused(goodText, takeText(listOf(touchA, touchB, "")))

    @Test
    fun AFingerOutOfItsRange_IsRefused() = assertRefused(goodText, goodText.replace("120 1 6", "120 10 6"))

    @Test
    fun APadOutOfItsRange_IsRefused() = assertRefused(goodText, goodText.replace("120 1 6", "120 1 9"))

    @Test
    fun APlaceOutsideThePad_IsRefused() {
        for (place in listOf("1.5 0.75", "-0.1 0.75", "0.25 1.5", "0.25 -0.1")) {
            assertRefused(goodText, goodText.replace("0.25 0.75", place))
        }
    }

    @Test
    fun AHoldOfNoTime_IsRefused() = assertRefused(goodText, goodText.replace("0 0 4 0.5 0.5 400", "0 0 4 0.5 0.5 0"))

    @Test
    fun AMoveAfterTheLift_IsRefused() = assertRefused(goodText, goodText.replace("300 30.0", "700 30.0"))

    @Test
    fun AMoveNotAfterTheDown_IsRefused() = assertRefused(goodText, goodText.replace("100 12.5", "0 12.5"))

    @Test
    fun AMoveOffsetBeyondTheLimit_IsRefused() {
        val over = MAX_OFFSET_DP + 1f
        for (offset in listOf("$over -8.5", "-$over -8.5", "30.0 $over", "30.0 -$over")) {
            assertRefused(goodText, goodText.replace("30.0 -8.5", offset))
        }
    }

    @Test
    fun MovesOutOfTimeOrder_AreRefused() = assertRefused(goodText, goodText.replace("300 30.0", "99 30.0"))

    @Test
    fun ATouchesOutOfTimeOrder_AreRefused() = assertRefused(goodText, takeText(listOf(touchB, touchA)))

    @Test
    fun AFingerDownBeforeItsLift_IsRefused() {
        // Down at the lift of the finger's touch is allowed; one ms earlier overlaps it.
        val good = takeText(listOf(touchA, touchB, "400 0 8 0.5 0.5 100"))
        assertRefused(good, good.replace("400 0 8", "399 0 8"))
    }

    @Test
    fun ATakeOfMoreTouchesThanTheLimit_IsRefused() {
        val touches = (0 until MAX_TOUCHES).map { "${it * 20L} 0 0 0.5 0.5 10" }
        assertRefused(takeText(touches), takeText(touches + "${MAX_TOUCHES * 20L} 0 0 0.5 0.5 10"))
    }

    @Test
    fun ATouchWithMoreMovesThanTheLimit_IsRefused() {
        val hold = MAX_MOVES_PER_TOUCH + 1L
        fun touchWith(moves: Int): String = "0 0 4 0.5 0.5 $hold" + (1..moves).joinToString("") { " $it 1.0 0.0" }
        assertRefused(takeText(listOf(touchWith(MAX_MOVES_PER_TOUCH))), takeText(listOf(touchWith(MAX_MOVES_PER_TOUCH + 1))))
    }

    @Test
    fun ATouchEndingAfterTheTimeLimit_IsRefused() =
        assertRefused(takeText(listOf("0 0 4 0.5 0.5 $MAX_TAKE_MS")), takeText(listOf("0 0 4 0.5 0.5 ${MAX_TAKE_MS + 1}")))

    @Test
    fun ATouch_IsPlacedInItsPadForEachLayout() {
        val take =
            DemoTake(
                listOf(
                    DemoTakeTouch(
                        downMs = 500,
                        finger = 0,
                        pad = 7,
                        xFraction = 0.5f,
                        yFraction = 0.25f,
                        holdMs = 300,
                        moves = listOf(DemoTakeMove(atMs = 100, xDp = 10f, yDp = -5f)),
                    ),
                ),
            )
        // Phone, 2 px per dp: pad 7 at (320, 640), 300 px square; down at (320 + 150, 640 + 75); move 20 px and -10 px.
        assertEquals(
            listOf(
                DemoWindowTouch(
                    downMs = 500,
                    finger = 0,
                    xPx = 470f,
                    yPx = 715f,
                    moves = listOf(DemoWindowMove(atMs = 100, xPx = 490f, yPx = 705f)),
                    liftMs = 800,
                ),
            ),
            demoTouches(take, phone),
        )
        // Wide, 3 px per dp: pad 7 at (170, 460), 150 × 200 px; down at (170 + 75, 460 + 50); move 30 px and -15 px.
        assertEquals(
            listOf(
                DemoWindowTouch(
                    downMs = 500,
                    finger = 0,
                    xPx = 245f,
                    yPx = 510f,
                    moves = listOf(DemoWindowMove(atMs = 100, xPx = 275f, yPx = 495f)),
                    liftMs = 800,
                ),
            ),
            demoTouches(take, wide),
        )
    }

    @Test
    fun AnEmptyTake_IsHeaderOnlyAndPlacesNothing() {
        val empty = DemoTake(emptyList())
        assertEquals("zenezing-demo 1\n", writeDemoTake(empty))
        assertEquals(DemoTakeResult.Playable(empty), parseDemoTake("zenezing-demo 1\n"))
        assertEquals(emptyList(), demoTouches(empty, phone))
        assertEquals(DemoTakeResult.Refused, parseDemoTake(""))
    }
}
