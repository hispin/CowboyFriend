package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.FirstLambing
import com.israel.cowboyfriend.UI.ewe.NumberTwin
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** when a new lambing asks for the number and the breed of the ewe, and when her number is taken (FirstLambing, NumberTwin) */
class FirstLambingTest {

    private val born = 1_600_000_000_000L

    private fun ewe(id: Int, number: Int?) = (Cow.create(number, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom).also {
        it.id = id
        it.created_at = born
    }

    @Test
    fun onlyAEweWithoutALambingIsAsked() {
        assertTrue(FirstLambing.isFirst(ewe(1, 5)))
        assertTrue(FirstLambing.isFirst(ewe(1, 5).also { it.calvings = listOf(Calving(calvedAt = born, outcome = CalvingOutcome.ABORTED)) }))
        assertFalse(FirstLambing.isFirst(ewe(1, 5).also { it.calvings = listOf(Calving(calvedAt = born, outcome = CalvingOutcome.DEAD)) }))
        //lambings from before, without a record
        assertFalse(FirstLambing.isFirst(ewe(1, 5).also { it.num_of_calvings = 2 }))
    }

    @Test
    fun aTakenNumberIsFoundOnlyWhenItWasChanged() {
        val mine = ewe(1, 5)
        val other = ewe(2, 7)
        val same = ewe(3, 5)
        val flock = listOf(mine, other, same)
        assertEquals(other, NumberTwin.of(mine, 7, born, flock))
        assertNull(NumberTwin.of(mine, 5, born, flock))
        assertNull(NumberTwin.of(mine, 8, born, flock))
        assertNull(NumberTwin.of(mine, null, born, flock))
        other.isCorpse = true
        assertNull(NumberTwin.of(mine, 7, born, flock))
    }
}
