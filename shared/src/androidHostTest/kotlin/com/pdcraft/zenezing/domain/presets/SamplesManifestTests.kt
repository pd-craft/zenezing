package com.pdcraft.zenezing.domain.presets

import com.pdcraft.zenezing.domain.bank.BankDefinition
import com.pdcraft.zenezing.domain.bank.BankId
import com.pdcraft.zenezing.domain.bank.ManifestParse
import com.pdcraft.zenezing.domain.bank.bankFiles
import com.pdcraft.zenezing.domain.bank.parseManifest
import com.pdcraft.zenezing.domain.catalogue.ParameterCatalogue
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The sample set the build packages against the shipped data: the manifest parses, the factory file's banks and every bank
 * constant are in it, and each clip file it names exists. The directory is `zenezing.samplesDir` (local.properties), which
 * shared/build.gradle.kts passes as the system property of the same name; without it the test fails, so no build is packaged
 * without samples.
 */
@Suppress("FunctionName")
class SamplesManifestTests {
    /** Every `BANK_…` constant of BankId.kt, read from the class so a new one is not forgotten; a value class is its text there. */
    @Suppress("ForbiddenMethodCall") // A test: the constants have no list of their own.
    private val bankConstants: List<BankId> =
        Class.forName("${BankId::class.java.packageName}.BankIdKt").declaredFields
            .filter { it.name.startsWith("BANK_") }
            .map { BankId(it.apply { isAccessible = true }.get(null) as String) }

    private fun samplesDir(): File {
        val path = System.getProperty("zenezing.samplesDir")
            ?: fail("zenezing.samplesDir is not set: put the sample banks directory in local.properties")
        val dir = File(path)
        assertTrue(dir.isDirectory, "zenezing.samplesDir is not a directory: ${dir.path}")
        return dir
    }

    private fun manifest(): List<BankDefinition> {
        val file = File(samplesDir(), "manifest.json")
        assertTrue(file.isFile, "no manifest.json in ${file.parent}")
        return when (val parse = parseManifest(file.readText())) {
            is ManifestParse.Invalid -> fail("${file.path}: ${parse.reason}")
            is ManifestParse.Parsed -> parse.banks
        }
    }

    @Test
    fun Manifest_HoldsEveryBankConstant() {
        val ids = manifest().map { it.id }
        assertTrue(bankConstants.size > 1, "no bank constant found")
        assertEquals(emptyList(), bankConstants.filter { it !in ids }, "bank constants the manifest lacks")
    }

    @Test
    fun Manifest_HoldsEveryFactoryBank() {
        val ids = manifest().map { it.id }
        val library = FactoryPresets.parseOrDefault(bundledFactoryFile().readBytes(), ParameterCatalogue.rows, ArrayList())
        assertEquals(emptyList(), library.presets.map { it.bank }.filter { it !in ids }, "factory Sound banks the manifest lacks")
    }

    @Test
    fun Manifest_EveryClipFileExists() {
        val dir = samplesDir()
        val missing = manifest().flatMap { bankFiles(it) }.map { it.file }.distinct().filter { !File(dir, it).isFile }
        assertEquals(emptyList(), missing, "clip files the manifest names but the sample directory lacks")
    }
}
