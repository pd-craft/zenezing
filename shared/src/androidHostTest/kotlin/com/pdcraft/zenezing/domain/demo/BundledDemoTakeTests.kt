package com.pdcraft.zenezing.domain.demo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BundledDemoTakeTests {
    @Test
    fun TheAppsOwnTake_Parses_AndHasTouches() {
        val result = parseDemoTake(File("../androidApp/src/main/assets/demo/demo.txt").readText())
        val take = assertIs<DemoTakeResult.Playable>(result).take
        assertTrue(take.touches.isNotEmpty())
    }
}
