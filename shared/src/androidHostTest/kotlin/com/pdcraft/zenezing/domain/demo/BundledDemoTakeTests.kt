package com.pdcraft.zenezing.domain.demo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@Suppress("FunctionName")
class BundledDemoTakeTests {
    @Test
    fun TheAppsOwnTake_Parses_AndHasTouches() {
        val take = assertNotNull(parseDemoTake(File("../androidApp/src/main/assets/demo/demo.txt").readText()))
        assertTrue(take.touches.isNotEmpty())
    }
}
