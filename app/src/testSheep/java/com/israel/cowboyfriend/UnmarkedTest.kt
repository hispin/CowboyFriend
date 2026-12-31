package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowIssues
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** An animal without a number is "not marked" in the sheep app, and the ear tag of a lamb is not used */
class UnmarkedTest {

    private fun lamb(number: Int?): Cow =
        Cow.create(number, null, "נקבה", null, "a@b.c", null, 1.0, 1.0, null, null, "עגל", null, null).apply { id = 7 }

    @After
    fun back() {
        CowIssues.earTagCounts = true
    }

    @Test
    fun theFilterShowsLivingAnimalsWithoutANumber() {
        assertTrue(CowFilter.UNMARKED.matches(lamb(null)))
        assertFalse(CowFilter.UNMARKED.matches(lamb(12)))
        assertFalse(CowFilter.UNMARKED.matches(lamb(null).apply { isCorpse = true }))
    }

    @Test
    fun aLambWithoutAnEarTagIsNotAProblemWhenTheTagIsNotUsed() {
        assertTrue("calf_without_tag" in CowIssues.of(lamb(12)))
        CowIssues.earTagCounts = false
        assertFalse("calf_without_tag" in CowIssues.of(lamb(12)))
    }

    //the cattle app keeps the number and the ear tag as they were
    @Test
    fun onlyTheSheepAppAsksForIt() {
        fun value(path: String, name: String) = Regex("<bool name=\"$name\">(\\w+)<").find(File(path).readText())?.groupValues?.get(1)
        assertEquals("false", value("src/main/res/values/ewe_card.xml", "unmarked_animals"))
        assertEquals("true", value("src/main/res/values/ewe_card.xml", "has_ear_tag"))
        assertEquals("true", value("src/sheep/res/values/ewe_card.xml", "unmarked_animals"))
        assertEquals("false", value("src/sheep/res/values/ewe_card.xml", "has_ear_tag"))
    }
}
