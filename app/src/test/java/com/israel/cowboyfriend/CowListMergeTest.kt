package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowListMerge
import com.israel.cowboyfriend.global.displayKey
import com.israel.cowboyfriend.global.serverKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

//a change that comes from the server while the screen is open: how it is put into the list that the phone shows
class CowListMergeTest {

    private fun cow(id: Int, number: Int, comment: String? = null): Cow =
        Cow.create(number, null, "נקבה", null, "a@b.c", comment, null, null, null, null, "פרה", null, null).also { it.id = id }

    @Test
    fun aNewCowIsAddedAndTheListStaysSortedByNumber() {
        val result = CowListMerge.upsert(listOf(cow(1, 10), cow(2, 30)), cow(3, 20))!!
        assertEquals(listOf(10, 20, 30), result.map { it.number })
    }

    @Test
    fun aChangedCowReplacesTheCowOfTheSameId() {
        val result = CowListMerge.upsert(listOf(cow(1, 10), cow(2, 20)), cow(2, 20, "limping"))!!
        assertEquals(2, result.size)
        assertEquals("limping", result.first { it.id == 2 }.comment)
    }

    @Test
    fun theSameCowFromTheServerChangesNothing() {
        //for example the echo of a save that this phone made itself
        assertNull(CowListMerge.upsert(listOf(cow(1, 10, "x")), cow(1, 10, "x")))
    }

    @Test
    fun aCowThatWaitsToBeSentIsNotReplaced() {
        val local = cow(1, 10, "local").also { it.pendingSync = true }
        assertNull(CowListMerge.upsert(listOf(local), cow(1, 10, "server")))
    }

    @Test
    fun theLastCalvingIsKeptBecauseTheTableDoesNotHoldIt() {
        val old = (cow(1, 10) as Mom).also { it.lastCalvingAt = 1234L; it.lastCalvingDifficulty = 2; it.hardCalvings = 1 }
        val result = CowListMerge.upsert(listOf(old), cow(1, 10, "new comment"))!!
        assertEquals(1234L, (result[0] as Mom).lastCalvingAt)
        assertEquals(2, (result[0] as Mom).lastCalvingDifficulty)
        assertEquals(1, (result[0] as Mom).hardCalvings)
    }

    @Test
    fun theGivenListIsNotChanged() {
        val list = listOf(cow(1, 10))
        CowListMerge.upsert(list, cow(2, 20))
        assertEquals(1, list.size)
    }

    @Test
    fun aDeletedCowIsRemoved() {
        val result = CowListMerge.delete(listOf(cow(1, 10), cow(2, 20)), 1)!!
        assertEquals(listOf(2), result.map { it.id })
    }

    @Test
    fun aDeletedCowThatIsNotInTheListChangesNothing() {
        assertNull(CowListMerge.delete(listOf(cow(1, 10)), 99))
    }

    @Test
    fun aDeletedCowThatWaitsToBeSentIsKept() {
        val local = cow(1, 10).also { it.pendingSync = true }
        assertNull(CowListMerge.delete(listOf(local), 1))
    }

    @Test
    fun theServerKeyCountsTheFieldsThatDataClassEqualsIgnores() {
        //the corpse, the health problems and the calvings are not fields of the constructor
        val a = cow(1, 10)
        val b = cow(1, 10).also { it.isCorpse = true }
        val c = cow(1, 10).also { it.mirroredHealthIssues = listOf("limp") }
        assertNotEquals(a.serverKey(), b.serverKey())
        assertNotEquals(a.serverKey(), c.serverKey())
        assertEquals(a.serverKey(), cow(1, 10).serverKey())
    }

    @Test
    fun theDisplayKeyAlsoCountsWhatTheCardShowsFromThePhone() {
        val a = cow(1, 10)
        val waiting = cow(1, 10).also { it.pendingSync = true }
        val named = cow(1, 10).also { it.momLabel = "12 ’24" }
        assertEquals(a.serverKey(), waiting.serverKey())
        assertNotEquals(a.displayKey(), waiting.displayKey())
        assertNotEquals(a.displayKey(), named.displayKey())
        assertNotNull(a.displayKey())
    }
}
