package com.pdcraft.zenezing.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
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
}
