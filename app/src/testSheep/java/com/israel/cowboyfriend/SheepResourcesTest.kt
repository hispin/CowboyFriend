package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Weighings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The texts and the numbers of the sheep app as the build merges them: a text of the sheep app wins over the one of main with the same name. it fails
 * when a text of the sheep app still speaks about cattle, which happens when a new text is added to main and not written again for the sheep. the tests
 * run in the folder of the module (app), so the files are read from src
 */
class SheepResourcesTest {

    //a word of cattle, also with the letters that stick to a Hebrew word ("the", "and", "to" and so on)
    private val hebrewCattle = Regex(
        "(^|[^א-ת])[והבלמשכ]{0,3}(פרה|פרות|פרת|פרים|פרי|פר|עגל|עגלה|עגלת|עגלות|עגלים|עגלי|שור|שוורים|בקר|רפת|בוקר|ביצים)(?![א-ת])"
    )
    private val englishCattle = Regex(
        "\\b(cows?|calf|calves|calving|calvings|calved|bulls?|steers?|heifers?|cattle|ranch|cowboy|herds?|barn|first-cows?|pastures?|grazing area)\\b",
        RegexOption.IGNORE_CASE
    )

    //name -> text of the strings, arrays and plurals of one file
    private fun texts(path: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path)).documentElement
        for (i in 0 until root.childNodes.length) {
            val node = root.childNodes.item(i) as? Element ?: continue
            result[node.tagName + " " + node.getAttribute("name")] = node.textContent
        }
        return result
    }

    private fun merged(folder: String): Map<String, String> =
        FILES.fold(emptyMap()) { all, file -> all + texts("src/main/res/$folder/$file") + texts("src/sheep/res/$folder/$file") }

    @Test
    fun noHebrewTextSpeaksAboutCattle() {
        val found = merged("values-iw").filterValues { hebrewCattle.containsMatchIn(it) }.keys
        assertTrue("write these again in app/src/sheep/res/values-iw/strings.xml: $found", found.isEmpty())
    }

    @Test
    fun noEnglishTextSpeaksAboutCattle() {
        //a Hebrew phone falls back to the default texts only for what has no Hebrew text, so the Hebrew of the default file is not looked at
        val found = merged("values").filterValues { englishCattle.containsMatchIn(it) }.keys
        assertTrue("write these again in app/src/sheep/res/values/strings.xml: $found", found.isEmpty())
    }

    //a text of the sheep app has to have the same name as one of main: a wrong name would change nothing
    @Test
    fun everySheepTextReplacesATextOfTheApp() {
        for (folder in listOf("values", "values-iw")) for (file in FILES) {
            val ofMain = FILES.flatMapTo(HashSet()) { texts("src/main/res/$folder/$it").keys }
            val unknown = (texts("src/sheep/res/$folder/$file").keys - ofMain).filter { it.substringBefore(' ') in TEXT_TAGS }
            assertTrue("no such text in main ($folder/$file): $unknown", unknown.isEmpty())
        }
    }

    //the other side: the cards of main are shared with the cattle app, so their words may not be of sheep
    @Test
    fun noTextOfTheCardsOfMainSpeaksAboutSheep() {
        val sheep = Regex("רחל|טלה|טלאים|כבש|\\b(ewes?|lambs?|lambings?|lambed|sheep|flock)\\b", RegexOption.IGNORE_CASE)
        for (folder in listOf("values", "values-iw")) {
            val found = FILES.filter { it != "strings.xml" }.flatMap { texts("src/main/res/$folder/$it").filterValues(sheep::containsMatchIn).keys }
            assertTrue("sheep words in main ($folder): $found", found.isEmpty())
        }
    }

    private companion object {
        val TEXT_TAGS = setOf("string", "plurals", "string-array")
        //the files of texts that the sheep app writes over
        val FILES = listOf("strings.xml", "ewe_card.xml", "lamb_card.xml", "group_card.xml", "settings.xml")
    }

    //the places that a text puts a number or a name in (%1$s, %d) are the same in both apps, otherwise the sheep app crashes when it shows the text
    @Test
    fun theSheepTextsHaveTheSamePlaceholders() {
        val place = Regex("%([0-9]\\$)?[sd]")
        for (folder in listOf("values", "values-iw")) {
            val main = texts("src/main/res/$folder/strings.xml")
            texts("src/sheep/res/$folder/strings.xml").forEach { (name, text) ->
                val expected = place.findAll(main[name].orEmpty()).map { it.value }.toList().sorted()
                assertEquals("$folder $name", expected, place.findAll(text).map { it.value }.toList().sorted())
            }
        }
    }

    //the highest weight of the odometer (a resource) is the highest weight that the app accepts (Species.kt)
    @Test
    fun theOdometerStopsAtTheHighestWeight() {
        val integers = texts("src/sheep/res/values/integers.xml")
        assertEquals(Weighings.MAX_KG.toInt().toString(), integers["integer weight_max_kg"])
    }
}
