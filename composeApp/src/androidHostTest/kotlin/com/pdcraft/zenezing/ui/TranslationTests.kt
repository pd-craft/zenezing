package com.pdcraft.zenezing.ui

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import org.w3c.dom.Element

/**
 * Keys whose translation may equal the English text: names, units, signs, numbers and words kept in English.
 * A key with no equal text needs no entry.
 */
private val ALLOWED_EQUAL: Set<String> = setOf(
    // Instrument, effect and pad layout names.
    "bank_saxello", "bank_dan_tranh", "bank_strumstick", "fx_shimmer_title", "fx_chorus_title", "fx_lo_fi_title",
    "pad_layout_group_wicki", "pad_layout_hijaz", "pad_layout_onoleo", "pad_layout_aegean",
    // Words kept in every language.
    "view_pro", "param_delay_mix_label", "param_reverb_mix_label", "param_distortion_mix_label", "param_chorus_mix_label",
    // The Stage view's shown name, and the rest of it after the logo.
    "view_stage", "view_stage_after_logo",
    // An audio term kept in English.
    "param_output_limiter_label",
    // Units and signs.
    "common_unit_st", "common_unit_oct", "common_unit_ct", "common_unit_ms", "common_unit_s", "common_unit_hz",
    "common_unit_khz", "common_unit_db", "option_minus_1_db", "option_minus_3_db", "option_minus_6_db",
    // The English file already holds the Hungarian sign-off and the name under it.
    "about_signature_greeting", "about_signature_name",
    // Each language is named in itself.
    "settings_language_hungarian", "settings_language_english",
)

private const val OTHER = "other"

/** Any Java format specifier: Compose fills only `%1$s` and `%1$d`, so `%1s` or `%s` in one language is a mistake to find. */
private val PLACEHOLDER = Regex("""%(\d+\$)?[-#+0,(]*\d*(\.\d+)?[a-zA-Z]""")

/** One resource as the check reads it: a string, or a plural with its text per quantity (`one`, `other`, ...). */
private sealed interface ResourceItem {
    data class Text(val value: String) : ResourceItem

    data class Plural(val forms: Map<String, String>) : ResourceItem
}

/**
 * The problems of one translation against the English file, each naming its key; empty when it holds. Pure: the caller
 * parses the files.
 */
private fun translationProblems(
    english: Map<String, ResourceItem>,
    translated: Map<String, ResourceItem>,
    allowedEqual: Set<String>,
): List<String> {
    val problems = ArrayList<String>()
    for (key in english.keys) if (key !in translated) problems += "$key: missing"
    for (key in translated.keys) if (key !in english) problems += "$key: not in English"
    for ((key, item) in translated) {
        val englishItem = english[key] ?: continue
        problems += itemProblems(key, englishItem, item, key in allowedEqual)
    }
    return problems
}

private fun itemProblems(key: String, english: ResourceItem, translated: ResourceItem, mayEqual: Boolean): List<String> =
    when (english) {
        is ResourceItem.Text -> when (translated) {
            is ResourceItem.Text -> textProblems(key, english.value, translated.value, mayEqual)
            is ResourceItem.Plural -> listOf("$key: a string in English, a plural here")
        }
        is ResourceItem.Plural -> when (translated) {
            is ResourceItem.Plural -> pluralProblems(key, english.forms, translated.forms, mayEqual)
            is ResourceItem.Text -> listOf("$key: a plural in English, a string here")
        }
    }

/** Each form of a plural is checked against the English `other` form. */
private fun pluralProblems(
    key: String,
    english: Map<String, String>,
    translated: Map<String, String>,
    mayEqual: Boolean,
): List<String> {
    val englishOther = english[OTHER]
    return when {
        englishOther == null -> listOf("$key: English plural without an other form")
        OTHER !in translated -> listOf("$key: plural without an other form")
        else -> translated.flatMap { (quantity, text) -> textProblems("$key ($quantity)", englishOther, text, mayEqual) }
    }
}

private fun textProblems(label: String, english: String, translated: String, mayEqual: Boolean): List<String> {
    if (translated.isBlank() && english.isNotBlank()) return listOf("$label: blank text")
    val problems = ArrayList<String>(2)
    val englishHolders = placeholdersOf(english)
    val translatedHolders = placeholdersOf(translated)
    if (englishHolders != translatedHolders) {
        problems += "$label: placeholders $englishHolders in English, $translatedHolders here"
    }
    if (translated == english && !mayEqual && hasLetters(english)) {
        problems += "$label: same text as English, and the key is not allowed"
    }
    return problems
}

/** Sorted, so a repeated placeholder counts as often as it is written. */
private fun placeholdersOf(text: String): List<String> = PLACEHOLDER.findAll(text).map { it.value }.sorted().toList()

private fun hasLetters(text: String): Boolean = PLACEHOLDER.replace(text, "").any { it.isLetter() }

/** Reads the `string` and `plurals` items of one strings.xml, by name, in file order; any other element fails the test. */
private fun parseResourceItems(file: File): Map<String, ResourceItem> {
    val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    val items = LinkedHashMap<String, ResourceItem>()
    val nodes = root.childNodes
    for (index in 0 until nodes.length) {
        val element = nodes.item(index) as? Element ?: continue
        val name = element.getAttribute("name")
        val item = when (element.tagName) {
            "string" -> ResourceItem.Text(element.textContent)
            "plurals" -> ResourceItem.Plural(pluralForms(element))
            else -> fail("${file.path}: <${element.tagName}> is not read by this test")
        }
        require(items.put(name, item) == null) { "${file.path}: $name is defined twice" }
    }
    return items
}

private fun pluralForms(plural: Element): Map<String, String> {
    val items = plural.getElementsByTagName("item")
    return (0 until items.length).associate { index ->
        val item = items.item(index) as Element
        item.getAttribute("quantity") to item.textContent
    }
}

/** The rules of translationProblems on small inputs, and the Compose string files of every language. */
@Suppress("FunctionName")
class TranslationTests {
    private val englishFixture: Map<String, ResourceItem> = mapOf(
        "greeting" to ResourceItem.Text("Hello %1\$s"),
        "mix" to ResourceItem.Text("Mix"),
        "gain" to ResourceItem.Text("+3"),
        "hits" to ResourceItem.Plural(mapOf("one" to "%1\$s hit", "other" to "%1\$s hits")),
    )

    private val translatedFixture: Map<String, ResourceItem> = mapOf(
        "greeting" to ResourceItem.Text("Szia %1\$s"),
        "mix" to ResourceItem.Text("Mix"),
        "gain" to ResourceItem.Text("+3"),
        "hits" to ResourceItem.Plural(mapOf("one" to "%1\$s ütés", "other" to "%1\$s ütés")),
    )

    @Test
    fun Translation_CleanPairHasNoProblems() {
        assertEquals(emptyList(), translationProblems(englishFixture, translatedFixture, setOf("mix")))
    }

    @Test
    fun Translation_MissingKeyIsNamed() {
        assertEquals(listOf("greeting: missing"), translationProblems(englishFixture, translatedFixture - "greeting", setOf("mix")))
    }

    @Test
    fun Translation_ExtraKeyIsNamed() {
        val extra = translatedFixture + ("extra" to ResourceItem.Text("Extra"))
        assertEquals(listOf("extra: not in English"), translationProblems(englishFixture, extra, setOf("mix")))
    }

    @Test
    fun Translation_StringAndPluralAreNotInterchangeable() {
        val pluralAsString = translatedFixture + ("hits" to ResourceItem.Text("%1\$s ütés"))
        val stringAsPlural = translatedFixture + ("greeting" to ResourceItem.Plural(mapOf("other" to "Szia %1\$s")))
        assertEquals(
            listOf("hits: a plural in English, a string here"),
            translationProblems(englishFixture, pluralAsString, setOf("mix")),
        )
        assertEquals(
            listOf("greeting: a string in English, a plural here"),
            translationProblems(englishFixture, stringAsPlural, setOf("mix")),
        )
    }

    @Test
    fun Translation_ChangedPlaceholderIsNamed() {
        val changed = translatedFixture + ("greeting" to ResourceItem.Text("Szia %2\$s"))
        assertEquals(
            listOf("greeting: placeholders [%1\$s] in English, [%2\$s] here"),
            translationProblems(englishFixture, changed, setOf("mix")),
        )
    }

    @Test
    fun Translation_RepeatedPlaceholderCounts() {
        val repeated = translatedFixture + ("greeting" to ResourceItem.Text("Szia %1\$s %1\$s"))
        assertEquals(
            listOf("greeting: placeholders [%1\$s] in English, [%1\$s, %1\$s] here"),
            translationProblems(englishFixture, repeated, setOf("mix")),
        )
    }

    @Test
    fun Translation_BlankTextIsNamed() {
        val blank = translatedFixture + ("greeting" to ResourceItem.Text("   "))
        assertEquals(listOf("greeting: blank text"), translationProblems(englishFixture, blank, setOf("mix")))
    }

    @Test
    fun Translation_EqualTextNeedsAnAllowedKey() {
        assertEquals(
            listOf("mix: same text as English, and the key is not allowed"),
            translationProblems(englishFixture, translatedFixture, emptySet()),
        )
    }

    @Test
    fun Translation_EqualSignsAndNumbersNeedNoKey() {
        val sign = mapOf("gain" to ResourceItem.Text("+3"))
        assertEquals(emptyList(), translationProblems(sign, sign, emptySet()))
    }

    @Test
    fun Translation_PluralWithoutOtherIsNamed() {
        val noOther = translatedFixture + ("hits" to ResourceItem.Plural(mapOf("one" to "%1\$s ütés")))
        assertEquals(listOf("hits: plural without an other form"), translationProblems(englishFixture, noOther, setOf("mix")))
    }

    @Test
    fun Translation_PluralFormIsCheckedAgainstOther() {
        val formChanged = translatedFixture + ("hits" to ResourceItem.Plural(mapOf("one" to "%1\$s ütés", "other" to "%2\$s ütés")))
        assertEquals(
            listOf("hits (other): placeholders [%1\$s] in English, [%2\$s] here"),
            translationProblems(englishFixture, formChanged, setOf("mix")),
        )
    }

    @Test
    fun Translations_EveryLanguageMatchesEnglish() {
        val dir = resourcesDir()
        val english = parseResourceItems(File(dir, "values/strings.xml"))
        assertTrue(english.isNotEmpty(), "no items in ${dir.path}/values/strings.xml")
        val directories = dir.listFiles().orEmpty()
            .filter { it.name.startsWith("values-") && File(it, "strings.xml").isFile }
        assertTrue(directories.isNotEmpty(), "no values-<lang>/strings.xml under ${dir.path}")
        val problems = directories.flatMap { directory ->
            val translated = parseResourceItems(File(directory, "strings.xml"))
            translationProblems(english, translated, ALLOWED_EQUAL).map { "${directory.name}: $it" }
        }
        assertEquals(emptyList(), problems)
    }

    private fun resourcesDir(): File {
        val path = System.getProperty("zenezing.composeResourcesDir")
            ?: fail("zenezing.composeResourcesDir is not set: composeApp/build.gradle.kts passes the resources directory")
        val dir = File(path)
        assertTrue(dir.isDirectory, "zenezing.composeResourcesDir is not a directory: ${dir.path}")
        return dir
    }
}
