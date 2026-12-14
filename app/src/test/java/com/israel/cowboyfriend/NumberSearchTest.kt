package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.NumberSearch
import org.junit.Assert.assertEquals
import org.junit.Test

/** the search by a typed number: which animals are shown and in what order */
class NumberSearchTest {

    private val numbers = listOf(1, 230, 2, 23, null, 123, 2301, 0)

    private fun find(typed: String) = NumberSearch.find(numbers, typed) { it }

    @Test
    fun theExactNumberComesFirstThenTheOnesThatBeginWithIt() {
        assertEquals(listOf(23, 230, 2301), find("23"))
        assertEquals(listOf(2, 23, 230, 2301), find("2"))
    }

    @Test
    fun onlyTheStartOfTheNumberCounts() {
        assertEquals(listOf(123), find("12"))
    }

    @Test
    fun zerosAtTheStartAreIgnored() {
        assertEquals(listOf(23, 230, 2301), find("023"))
        assertEquals(listOf(0), find("00"))
    }

    @Test
    fun exactLeavesOnlyTheTypedNumber() {
        assertEquals(listOf(2), NumberSearch.exact(find("2"), "2") { it })
        assertEquals(listOf(23), NumberSearch.exact(find("023"), "023") { it })
        assertEquals(emptyList<Int?>(), NumberSearch.exact(find("12"), "12") { it })
    }

    @Test
    fun nothingTypedOrNoSuchNumberFindsNothing() {
        assertEquals(emptyList<Int?>(), find(""))
        assertEquals(emptyList<Int?>(), find("9"))
    }
}
