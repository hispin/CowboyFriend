package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowLabels
import org.junit.Assert.assertEquals
import org.junit.Test

//the order of the lists: by number, and animals with the same number (it is used again in other years) by the date of birth
class CowOrderTest {

    private val year2023 = 1_690_000_000_000L
    private val year2026 = 1_790_000_000_000L

    private fun cow(id: Int, number: Int?, born: Long?, type: String = "פרה"): Cow {
        val cow = Cow.create(number, null, null, null, "a@b.c", null, 32.9, 35.7, null, null, type, null, true)
        cow.id = id
        cow.created_at = born
        return cow
    }

    @Test
    fun theSameNumberIsOrderedByTheYearOfBirth() {
        val newer = cow(1, 16, year2026, "עגל")
        val older = cow(2, 16, year2023)
        val other = cow(3, 13, year2026)
        val sorted = listOf(newer, older, other).sortedWith(CowLabels.byNumberThenBirth)
        assertEquals(listOf(3, 2, 1), sorted.map { it.id })
    }

    @Test
    fun theNumberStillComesFirst() {
        val a = cow(1, 2, year2026)
        val b = cow(2, 10, year2023)
        assertEquals(listOf(1, 2), listOf(b, a).sortedWith(CowLabels.byNumberThenBirth).map { it.id })
    }

    @Test
    fun anAnimalWithoutABirthDateComesFirstAmongTheSameNumber() {
        val known = cow(1, 7, year2023)
        val unknown = cow(2, 7, null)
        assertEquals(listOf(2, 1), listOf(known, unknown).sortedWith(CowLabels.byNumberThenBirth).map { it.id })
    }
}
