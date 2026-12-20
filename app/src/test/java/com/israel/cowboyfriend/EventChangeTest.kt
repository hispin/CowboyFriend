package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyCheckUndo
import com.israel.cowboyfriend.classes.PregnancyChecks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** fixing an event that is saved: its day, and what a wrong pregnancy check did to the pregnancy */
class EventChangeTest {

    private val day = 86_400_000L

    private fun mom() = (Cow.create(7, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom).also { it.id = 7 }

    //the check is added and does its part, as when it is saved
    private fun check(cow: Cow, result: CheckResult, at: Long) = PregnancyCheck(cow.id, at, result).also {
        cow.events = listOf(it) + cow.events
        PregnancyChecks.effects(cow, it, at, null)
    }

    @Test
    fun theDayMovesAndAnEventIsNeverClosedBeforeItBegan() {
        val ofOneDay = PregnancyCheck(7, 10 * day).apply { moveTo(8 * day) }
        assertEquals(8 * day, ofOneDay.closedAt)
        val closed = Injury(7, 10 * day).apply { close(20 * day) }
        closed.moveTo(12 * day)
        assertEquals(20 * day, closed.closedAt)
        closed.moveTo(25 * day)
        assertEquals(25 * day, closed.closedAt)
        assertNull(Injury(7, 10 * day).apply { moveTo(5 * day) }.closedAt)
    }

    @Test
    fun aWrongPregnantCheckTakesAwayThePregnancyThatItOpened() {
        val cow = mom()
        val check = check(cow, CheckResult.PREGNANT, 10 * day)
        val undone = PregnancyCheckUndo.undo(cow, check)
        assertEquals(cow.events.filterIsInstance<Pregnancy>(), undone.removed)
        assertTrue(undone.changed.isEmpty())
    }

    @Test
    fun aPregnancyThatWasThereBeforeIsOnlyNotConfirmed() {
        val cow = mom()
        val pregnancy = Pregnancy(7, 2 * day, matingDate = 2 * day)
        cow.events = listOf(pregnancy)
        val undone = PregnancyCheckUndo.undo(cow, check(cow, CheckResult.PREGNANT, 10 * day))
        assertEquals(listOf(pregnancy), undone.changed)
        assertTrue(undone.removed.isEmpty() && pregnancy.isOpen() && pregnancy.confirmedAt == null)
    }

    @Test
    fun aWrongEmptyCheckGivesThePregnancyBackUnlessSheLambedSince() {
        val cow = mom()
        val pregnancy = Pregnancy(7, 2 * day)
        cow.events = listOf(pregnancy)
        val check = check(cow, CheckResult.EMPTY, 10 * day)
        assertTrue(!pregnancy.isOpen())
        cow.calvings = listOf(Calving(motherId = 7, calvedAt = 30 * day))
        assertTrue(PregnancyCheckUndo.undo(cow, check).changed.isEmpty())
        cow.calvings = listOf(Calving(motherId = 7, calvedAt = day))
        assertEquals(listOf(pregnancy), PregnancyCheckUndo.undo(cow, check).changed)
        assertTrue(pregnancy.isOpen() && pregnancy.closedAt == null)
    }
}
