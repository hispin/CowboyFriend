package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.EventStatus
import com.israel.cowboyfriend.classes.EventSummary
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.SuspectedAbortion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Who may get a pregnancy or a suspected abortion, what a decision about a suspicion changes, and how a pregnancy looks on the card */
class PregnancyEventsTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun cow(type: String = "פרה"): Cow = Cow.create(12, null, "נקבה", null, "a@b.c", null, null, null, null, null, type, null, null).also { it.id = 7 }

    private fun pregnancy(id: String = "p-1", expectedIn: Int? = 100) =
        Pregnancy(animalId = 7, openedAt = now - 180 * day, matingDate = now - 180 * day, expectedCalvingDate = expectedIn?.let { now + it * day })
            .also { it.id = id }

    private fun suspicion(id: String = "s-1", pregnancyId: String? = "p-1") =
        SuspectedAbortion(animalId = 7, openedAt = now, pregnancyId = pregnancyId).also { it.id = id }

    @Test
    fun aMotherThatIsNotPregnantCanGetAPregnancyAndNotAnAbortion() {
        val cow = cow()
        assertTrue(PregnancyEvents.canAddPregnancy(cow))
        assertFalse(PregnancyEvents.canAddSuspectedAbortion(cow))
    }

    @Test
    fun aPregnantMotherCanGetASuspicionAndNotASecondPregnancy() {
        val cow = cow()
        cow.events = listOf(pregnancy())
        assertFalse(PregnancyEvents.canAddPregnancy(cow))
        assertTrue(PregnancyEvents.canAddSuspectedAbortion(cow))
    }

    @Test
    fun theOldMarkPregnantCountsForAnAnimalThatHasNoEvents() {
        val cow = cow()
        cow.mirroredHealthIssues = listOf("pregnant")
        assertTrue(PregnancyEvents.isPregnant(cow))
        assertFalse(PregnancyEvents.canAddPregnancy(cow))
        assertTrue(PregnancyEvents.canAddSuspectedAbortion(cow))
    }

    @Test
    fun aPregnancyThatEndedAllowsANewOneAndAnOpenSuspicionAllowsNoSecond() {
        val cow = cow()
        val ended = pregnancy().also { it.end(null, now - day) }
        cow.events = listOf(ended)
        assertTrue(PregnancyEvents.canAddPregnancy(cow))

        cow.events = listOf(pregnancy("p-2"), suspicion())
        assertFalse(PregnancyEvents.canAddSuspectedAbortion(cow))
    }

    @Test
    fun onlyAMotherThatIsAliveCanBePregnant() {
        assertFalse(PregnancyEvents.canAddPregnancy(cow("עגל")))
        assertFalse(PregnancyEvents.canAddPregnancy(cow("שור")))
        val dead = cow().also { it.isCorpse = true }
        assertFalse(PregnancyEvents.canAddPregnancy(dead))
        assertFalse(PregnancyEvents.canAddSuspectedAbortion(dead))
    }

    @Test
    fun aConfirmedAbortionClosesTheSuspicionAndEndsThePregnancy() {
        val cow = cow()
        val pregnancy = pregnancy()
        val suspicion = suspicion()
        cow.events = listOf(suspicion, pregnancy)

        val changed = PregnancyEvents.resolveSuspectedAbortion(cow, suspicion, confirmed = true, now = now + day)

        assertEquals(listOf<Any>(suspicion, pregnancy), changed)
        assertEquals(true, suspicion.confirmed)
        assertEquals(EventStatus.CLOSED, suspicion.status)
        assertEquals(now + day, suspicion.closedAt)
        assertFalse(pregnancy.isOpen())
        assertEquals(now + day, pregnancy.closedAt)
    }

    @Test
    fun aSuspicionThatIsRuledOutLeavesThePregnancyGoing() {
        val cow = cow()
        val pregnancy = pregnancy()
        val suspicion = suspicion()
        cow.events = listOf(suspicion, pregnancy)

        val changed = PregnancyEvents.resolveSuspectedAbortion(cow, suspicion, confirmed = false, now = now + day)

        assertEquals(listOf<Any>(suspicion), changed)
        assertEquals(false, suspicion.confirmed)
        assertFalse(suspicion.isOpen())
        assertTrue(pregnancy.isOpen())
    }

    @Test
    fun theAbortionEndsThePregnancyThatTheSuspicionPointsTo() {
        val cow = cow()
        val older = pregnancy("p-old").also { it.end(null, now - 300 * day) }
        val current = pregnancy("p-2")
        val suspicion = suspicion(pregnancyId = "p-2")
        cow.events = listOf(suspicion, current, older)

        val changed = PregnancyEvents.resolveSuspectedAbortion(cow, suspicion, confirmed = true, now = now)

        assertSame(current, changed[1])
        assertEquals(2, changed.size)
        assertFalse(current.isOpen())
    }

    @Test
    fun aConfirmedAbortionOfAnAnimalWithNoPregnancyEventOnlyClosesTheSuspicion() {
        val cow = cow()
        val suspicion = suspicion(pregnancyId = null)
        cow.events = listOf(suspicion)

        val changed = PregnancyEvents.resolveSuspectedAbortion(cow, suspicion, confirmed = true, now = now)

        assertEquals(listOf<Any>(suspicion), changed)
        assertNull(PregnancyEvents.openPregnancy(cow))
    }

    // ----- a calving ends the pregnancy -----

    @Test
    fun aCalvingEndsThePregnancyThatGoesOn() {
        val cow = cow()
        val pregnancy = pregnancy()
        cow.events = listOf(pregnancy)

        val changed = PregnancyEvents.endForCalving(cow, CalvingOutcome.ALIVE, now)

        assertEquals(listOf<Any>(pregnancy), changed)
        assertFalse(pregnancy.isOpen())
        assertEquals(now, pregnancy.closedAt)
        assertFalse(PregnancyEvents.isPregnant(cow))
    }

    @Test
    fun aCalvingOfAnAnimalThatWasNotPregnantChangesNothing() {
        val cow = cow()
        assertTrue(PregnancyEvents.endForCalving(cow, CalvingOutcome.ALIVE, now).isEmpty())
        //a pregnancy that ended before is not touched
        val ended = pregnancy().also { it.end(null, now - 10 * day) }
        cow.events = listOf(ended)
        assertTrue(PregnancyEvents.endForCalving(cow, CalvingOutcome.DEAD, now).isEmpty())
        assertEquals(now - 10 * day, ended.closedAt)
    }

    @Test
    fun aLiveCalfRulesOutASuspicionAndAnAbortionConfirmsIt() {
        val alive = cow().also { it.events = listOf(suspicion("s-a"), pregnancy("p-a")) }
        val changedAlive = PregnancyEvents.endForCalving(alive, CalvingOutcome.ALIVE, now)
        assertEquals(2, changedAlive.size)
        assertEquals(false, (alive.events[0] as SuspectedAbortion).confirmed)

        val aborted = cow().also { it.events = listOf(suspicion("s-b"), pregnancy("p-b")) }
        val changedAborted = PregnancyEvents.endForCalving(aborted, CalvingOutcome.ABORTED, now)
        assertEquals(2, changedAborted.size)
        assertEquals(true, (aborted.events[0] as SuspectedAbortion).confirmed)
    }

    @Test
    fun aDeadCalfAtTermEndsThePregnancyAndLeavesTheSuspicionOpen() {
        val cow = cow()
        val suspicion = suspicion()
        val pregnancy = pregnancy()
        cow.events = listOf(suspicion, pregnancy)

        val changed = PregnancyEvents.endForCalving(cow, CalvingOutcome.DEAD, now)

        assertEquals(listOf<Any>(pregnancy), changed)
        assertTrue(suspicion.isOpen())
        assertNull(suspicion.confirmed)
    }

    // ----- how a pregnancy looks on the card -----

    @Test
    fun aPregnancyIsQuietUntilTheCalvingIsNearAndThenItIsAmber() {
        val far = pregnancy(expectedIn = 100)
        val near = pregnancy(expectedIn = EventSummary.NEAR_CALVING_DAYS)
        val late = pregnancy(expectedIn = -3)
        val unknown = pregnancy(expectedIn = null)

        assertEquals(EventSummary.Tone.STATE, EventSummary.toneOf(far, emptyList(), now))
        assertEquals(EventSummary.Tone.NEAR, EventSummary.toneOf(near, emptyList(), now))
        assertEquals(EventSummary.Tone.NEAR, EventSummary.toneOf(late, emptyList(), now))
        assertEquals(EventSummary.Tone.STATE, EventSummary.toneOf(unknown, emptyList(), now))
    }

    @Test
    fun aSuspectedAbortionComesBeforeAPregnancyOnTheCardAndIsNotTreated() {
        val cow = cow()
        cow.events = listOf(pregnancy(expectedIn = 5), suspicion(), MedicalProblem(7, now, healthIssueCode = "eye").also { it.id = "m-1" })

        val items = EventSummary.shownEvents(cow, now)

        //the problem and the suspicion need attention, the pregnancy that is near comes after them
        assertEquals(EventSummary.Tone.PROBLEM, items[0].tone)
        assertEquals(EventSummary.Tone.PROBLEM, items[1].tone)
        assertEquals(EventSummary.Tone.NEAR, items[2].tone)
    }
}
