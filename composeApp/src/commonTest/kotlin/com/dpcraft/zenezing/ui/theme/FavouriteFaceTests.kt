package com.dpcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import com.dpcraft.zenezing.domain.settings.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame

@Suppress("FunctionName")
class FavouriteFaceTests {
    private val plain = ButtonLook(container = Color.Transparent, content = Color.White, border = null)
    private val other = ButtonLook(container = Color.Transparent, content = Color.Black, border = null)

    @Test
    fun Slot_PicksItsFaceAndWrapsAtTheEnd() {
        val faces = listOf(plain, other)
        assertSame(plain, favouriteFaceAt(faces, 0))
        assertSame(other, favouriteFaceAt(faces, 1))
        assertSame(plain, favouriteFaceAt(faces, 2))
    }

    @Test
    fun Christmas_EveryFavouriteHasItsOwnColour() {
        val faces = themeValuesFor(WindowSizeClassBucket.Compact, ThemeMode.Christmas).controls.favouriteFaces
        assertEquals(4, faces.size)
        assertEquals(4, faces.mapNotNull { it.knit?.top }.toSet().size)
    }

    @Test
    fun Studio_OneOutlinedFaceForEverySlot() {
        for (mode in listOf(ThemeMode.Dark, ThemeMode.Light)) {
            val faces = themeValuesFor(WindowSizeClassBucket.Compact, mode).controls.favouriteFaces
            assertEquals(1, faces.size, "$mode")
            assertNotNull(faces[0].border, "$mode")
        }
    }
}
