package com.pdcraft.zenezing.domain.festive

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Reads the art files from the `shared` module's working directory (Gradle host tests run there). */
@Suppress("FunctionName")
class PadFormArtParityTests {
    @Test
    fun EveryFormsPath_MatchesItsArtFile() {
        for (form in PadForm.entries) {
            val art = padFormArt(form)
            val file = File("../art/pad-forms/v1/${art.file}")
            assertTrue(file.isFile, "art file not found: ${file.absolutePath}")
            val paths = PATH_DATA.findAll(file.readText()).map { it.groupValues[1] }.toList()
            assertEquals(1, paths.size, "${art.file} paths")
            assertEquals(tokens(paths[0]), tokens(art.path), "$form")
        }
    }

    private fun tokens(path: String): List<String> = path.split(WHITESPACE).filter { it.isNotEmpty() }

    private companion object {
        val PATH_DATA = Regex("""<path d="([^"]*)"""")
        val WHITESPACE = Regex("\\s+")
    }
}
