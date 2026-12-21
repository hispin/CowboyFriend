package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.LambingChange
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.SuspectedAbortion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** what changes when a lambing is fixed or deleted (LambingChange) */
class LambingChangeTest {

    private val day = 86_400_000L
    private val at = 1_700_000_000_000L
    private val calving = Calving(id = "c", calvedAt = at, litterSize = 2, calfIds = listOf(2, 3))
    private val pregnancy = Pregnancy(1, at - 100 * day)

    private fun ewe() = (Cow.create(1, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom).also {
        it.id = 1
        it.calvings = listOf(calving)
        it.events = listOf(pregnancy)
    }

    @Test
    fun thePregnancyThatItEndedIsOpenAgain() {
        val suspicion = SuspectedAbortion(1, at - 5 * day)
        val ewe = ewe().also { it.events = listOf(pregnancy, suspicion) }
        PregnancyEvents.endForCalving(ewe, CalvingOutcome.ALIVE, at)
        val events = LambingChange.toReopen(ewe, calving)
        assertEquals(listOf(pregnancy, suspicion), events)
        LambingChange.reopen(events)
        assertTrue(ewe.isPregnant() && suspicion.isOpen())
        assertNull(suspicion.confirmed)
    }

    @Test
    fun itStaysClosedWhenSomethingCameAfterIt() {
        val ewe = ewe()
        PregnancyEvents.endForCalving(ewe, CalvingOutcome.ALIVE, at)
        ewe.events = ewe.events + PregnancyCheck(1, at + day, CheckResult.EMPTY)
        assertTrue(LambingChange.toReopen(ewe, calving).isEmpty())
        ewe.events = listOf(pregnancy)
        ewe.calvings = ewe.calvings + Calving(calvedAt = at + 200 * day)
        assertTrue(LambingChange.toReopen(ewe, calving).isEmpty())
        //a pregnancy that ended on another day is not of this lambing
        pregnancy.closedAt = at - 3 * day
        assertTrue(LambingChange.endedBy(ewe, calving).isEmpty())
    }

    @Test
    fun theMilkIsSentOnlyWhenItWasChanged() {
        assertEquals(0, LambingChange.fields(calving, calving.copy()).length())
        val fields = LambingChange.fields(calving, calving.copy(milkScore = 4))
        assertEquals(listOf("milk_score"), fields.keys().asSequence().toList())
        assertEquals(4, fields.getInt("milk_score"))
        assertTrue(LambingChange.fields(calving.copy(milkScore = 4), calving).isNull("milk_score"))
    }

    @Test
    fun onlyALambThatWasBornThenMovesWithTheDay() {
        fun lamb(id: Int, born: Long?) = Cow.create(id, null, null, null, null, null, null, null, null, null, "עגל", null, false).also {
            it.id = id
            it.created_at = born
        }
        val flock = listOf(lamb(2, at), lamb(3, at - 9 * day), lamb(4, at))
        assertEquals(listOf(2), LambingChange.bornThen(calving, flock).map { it.id })
    }

    @Test
    fun theOldMarkOfAPregnancyIsTakenOff() {
        val ewe = ewe().also { it.events = emptyList(); it.mirroredHealthIssues = listOf("pregnant", "lameness") }
        assertTrue(PregnancyEvents.isPregnant(ewe))
        assertTrue(LambingChange.endOldMark(ewe))
        assertFalse(PregnancyEvents.isPregnant(ewe))
        assertEquals(listOf("lameness"), ewe.mirroredHealthIssues)
        assertFalse(LambingChange.endOldMark(ewe))
        //an open event is the truth, and the mark is its copy
        ewe.events = listOf(pregnancy)
        ewe.mirroredHealthIssues = listOf("pregnant")
        assertFalse(LambingChange.endOldMark(ewe))
    }

    @Test
    fun onlyTheLastLambingIsFresh() {
        val ewe = ewe()
        assertTrue(LambingChange.isFresh(ewe, calving, at + 10 * day))
        assertFalse(LambingChange.isFresh(ewe, calving, at + 90 * day))
        ewe.calvings = ewe.calvings + Calving(calvedAt = at + 5 * day)
        assertFalse(LambingChange.isFresh(ewe, calving, at + 10 * day))
    }

    @Test
    fun oneDayIsOneLambing() {
        val ewe = ewe().also { it.calvings = listOf(calving, Calving(calvedAt = at + 300 * day)) }
        assertTrue(LambingChange.isTaken(ewe, calving, at + 300 * day + 5))
        assertFalse(LambingChange.isTaken(ewe, calving, at + 5))
    }

    @Test
    fun onlyWhatChangedIsSent() {
        assertEquals(0, LambingChange.fields(calving, calving.copy(notes = null)).length())
        val fields = LambingChange.fields(calving.copy(latitude = 1.0, longitude = 2.0), calving.copy(difficulty = 2))
        assertEquals(setOf("difficulty", "latitude", "longitude"), fields.keys().asSequence().toSet())
        assertTrue(fields.isNull("latitude"))
    }
}
