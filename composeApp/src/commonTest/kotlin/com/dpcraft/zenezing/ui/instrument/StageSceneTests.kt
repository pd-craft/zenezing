package com.dpcraft.zenezing.ui.instrument

import androidx.compose.ui.unit.dp
import com.dpcraft.zenezing.domain.settings.ThemeMode
import com.dpcraft.zenezing.ui.theme.WindowSizeClassBucket
import com.dpcraft.zenezing.ui.theme.themeValuesFor
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("FunctionName")
class StageSceneTests {
    private val look = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas).stage!!

    @Test
    fun Fits_AtTheMinimumRoomAndAbove_NotBelow() {
        assertTrue(stageSceneFits(look.minHeight, look.minHeight))
        assertTrue(stageSceneFits(look.minHeight + 1.dp, look.minHeight))
        assertFalse(stageSceneFits(look.minHeight - 1.dp, look.minHeight))
    }

    @Test
    fun Studio_HasNoScene() {
        for (studio in listOf(ThemeMode.Dark, ThemeMode.Light)) {
            assertNull(themeValuesFor(WindowSizeClassBucket.Compact, studio).stage, "$studio")
        }
    }
}
