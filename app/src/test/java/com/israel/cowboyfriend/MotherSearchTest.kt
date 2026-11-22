package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MotherSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** Who can be the mother of a new calf, and how she is found by typing or by voice */
class MotherSearchTest {

    private fun born(year: Int) = Calendar.getInstance().apply { set(year, Calendar.JUNE, 15) }.timeInMillis

    private fun animal(id: Int, number: Int, type: String, year: Int, dead: Boolean = false): Cow =
        Cow.create(number, null, "נקבה", null, null, null, null, null, null, null, type, null, null).also {
            it.id = id
            it.created_at = born(year)
            it.isCorpse = dead
        }

    private val herd = listOf(
        animal(1, 12, "פרה", 2024),
        animal(2, 12, "פרה", 2020),
        animal(3, 124, "בכירה", 2023),
        animal(4, 7, "פרה", 2019, dead = true),
        animal(5, 30, "עגל", 2026),
        animal(6, 5, "שור", 2018)
    )

    @Test
    fun onlyAFirstCowOrACowThatIsAliveCanBeAMother() {
        val mothers = MotherSearch.mothers(herd)
        //the dead cow, the calf and the bull are not in the list, and the others are by number and then by birth day
        assertEquals(listOf(2, 1, 3), mothers.map { it.id })
    }

    @Test
    fun typingDigitsKeepsTheMothersWhoseNumberStartsWithThem() {
        val mothers = MotherSearch.mothers(herd)
        assertEquals(listOf(2, 1, 3), MotherSearch.filter(mothers, "1").map { it.id })
        assertEquals(listOf(3), MotherSearch.filter(mothers, "124").map { it.id })
        assertTrue(MotherSearch.filter(mothers, "9").isEmpty())
        //nothing typed, or no digit in it: everybody
        assertEquals(3, MotherSearch.filter(mothers, "").size)
        assertEquals(3, MotherSearch.filter(mothers, " a ").size)
    }

    @Test
    fun aSpokenNumberFindsTheCowsWithExactlyThatNumberAndTheYearNarrowsIt() {
        val mothers = MotherSearch.mothers(herd)
        //12 is the number of two cows of different years: the year says which one
        assertEquals(listOf(2, 1), MotherSearch.byVoice(mothers, 12, null).map { it.id })
        assertEquals(listOf(1), MotherSearch.byVoice(mothers, 12, 24).map { it.id })
        //124 is not 12: the number must be the same
        assertEquals(listOf(3), MotherSearch.byVoice(mothers, 124, null).map { it.id })
        assertTrue(MotherSearch.byVoice(mothers, 99, null).isEmpty())
    }

    @Test
    fun theYearOfBirthIsTheLastTwoDigitsAndNullWhenUnknown() {
        assertEquals(24, MotherSearch.birthYearTwoDigits(animal(9, 1, "פרה", 2024)))
        val unknown = animal(10, 1, "פרה", 2024).also { it.created_at = null }
        assertNull(MotherSearch.birthYearTwoDigits(unknown))
    }
}
