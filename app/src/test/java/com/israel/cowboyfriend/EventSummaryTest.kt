package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowHistory
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.EventSummary
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.offline.CowJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the card shows about the events and the treatments, and the rows of the history screen */
class EventSummaryTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun cow(): Cow = Cow.create(12, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null).also { it.id = 7 }

    private fun problem(id: String, openedDaysAgo: Int, code: String = "lameness") =
        MedicalProblem(animalId = 7, openedAt = now - openedDaysAgo * day, healthIssueCode = code).also { it.id = id }

    //the weaning is a row of the history (everything, and the events), also after the calf grew up; a calf that is made again is not weaned
    @Test
    fun theWeaningStaysInTheHistoryOfAnAnimalThatGrewUp() {
        val calf = Cow.create(90, null, "זכר", null, "a@b.c", null, null, null, null, null, CowLabels.storedType(CowLabels.TYPE_CALF), null, null).also { it.id = 9 }
        calf.weanedAt = now - 3 * day
        val grown = calf.convertTo(CowLabels.storedType(CowLabels.TYPE_BREEDING_CALF))
        grown.events = listOf(MedicalProblem(animalId = 9, openedAt = now - 5 * day, healthIssueCode = "eye").also { it.id = "e-9"; it.close(now - 4 * day) })
        for (filter in listOf(CowHistory.Filter.ALL, CowHistory.Filter.EVENTS)) {
            val rows = CowHistory.build(grown, filter)
            assertEquals(now - 3 * day, (rows[0] as CowHistory.Row.WeanedRow).weanedAt)
            assertTrue(rows[1] is CowHistory.Row.EventRow)
        }
        assertTrue(CowHistory.build(grown, CowHistory.Filter.TREATMENTS).isEmpty())
        //kept on the phone
        assertEquals(grown.weanedAt, CowJson.fromJson(CowJson.toJson(grown)).weanedAt)
        //made a calf again: not weaned
        assertNull(grown.convertTo(CowLabels.storedType(CowLabels.TYPE_CALF)).weanedAt)
    }

    @Test
    fun anOpenProblemThatIsNotTreatedComesBeforeATreatedOneAndBeforeAPregnancy() {
        val cow = cow()
        val untreated = problem("e-1", 5)
        val treated = problem("e-2", 1, "eye")
        val pregnancy = Pregnancy(animalId = 7, openedAt = now - 2 * day).also { it.id = "e-3" }
        cow.events = listOf(pregnancy, treated, untreated)
        cow.treatments = listOf(Treatment(id = "t-1", eventIds = listOf("e-2")))

        val items = EventSummary.shownEvents(cow, now)

        assertEquals(listOf("e-1", "e-2", "e-3"), items.map { it.event.id })
        assertEquals(
            listOf(EventSummary.Tone.PROBLEM, EventSummary.Tone.TREATED, EventSummary.Tone.STATE),
            items.map { it.tone }
        )
        assertEquals(listOf(false, true, false), items.map { it.treated })
    }

    @Test
    fun anEventClosedLessThan14DaysAgoIsShownAndAnOlderOneIsNot() {
        val cow = cow()
        val recent = problem("e-1", 30).also { it.close(now - 3 * day) }
        val old = problem("e-2", 40).also { it.close(now - 20 * day) }
        val edge = problem("e-3", 40).also { it.close(now - 14 * day) }
        cow.events = listOf(recent, old, edge)

        val items = EventSummary.shownEvents(cow, now)

        //14 days is still inside the window, 20 days is out
        assertEquals(listOf("e-1", "e-3"), items.map { it.event.id })
        assertTrue(items.all { it.tone == EventSummary.Tone.CLOSED })
    }

    @Test
    fun openEventsComeBeforeClosedOnesAndTheWindowCanBeChanged() {
        val cow = cow()
        val closed = problem("e-1", 30).also { it.close(now - 5 * day) }
        val open = problem("e-2", 1, "bloat")
        cow.events = listOf(closed, open)

        assertEquals(listOf("e-2", "e-1"), EventSummary.shownEvents(cow, now).map { it.event.id })
        //a window of 3 days drops the event that was closed 5 days ago
        assertEquals(listOf("e-2"), EventSummary.shownEvents(cow, now, 3 * day).map { it.event.id })
    }

    @Test
    fun aDeathIsNotOnTheCardAndAnInjuryAndAnAttackAreProblems() {
        val cow = cow()
        val injury = Injury(animalId = 7, openedAt = now - day).also { it.id = "e-1" }
        val attack = Attack(animalId = 7, openedAt = now - 2 * day, predator = "wolf").also { it.id = "e-2" }
        val death = Death(animalId = 7, diedAt = now).also { it.id = "e-3" }
        cow.events = listOf(death, injury, attack)

        val items = EventSummary.shownEvents(cow, now)

        assertEquals(listOf("e-1", "e-2"), items.map { it.event.id })
        assertTrue(items.all { it.tone == EventSummary.Tone.PROBLEM })
    }

    @Test
    fun theLastTreatmentIsTheLatestOneOfAnyKind() {
        val cow = cow()
        assertNull(EventSummary.lastTreatment(cow))
        cow.treatments = listOf(
            Treatment(id = "t-1", type = TreatmentType.MEDICINE, date = now - 9 * day),
            Treatment(id = "t-2", type = TreatmentType.VACCINE, date = now - 2 * day),
            Treatment(id = "t-3", type = TreatmentType.ACTION, date = now - 5 * day)
        )
        assertEquals("t-2", EventSummary.lastTreatment(cow)?.id)
    }

    @Test
    fun theWithdrawalThatLastsTheLongestIsFoundAndAnEndedOneIsNot() {
        val cow = cow()
        cow.treatments = listOf(
            Treatment(id = "t-1", date = now - 9 * day, milkWithdrawalUntil = now - day),
            Treatment(id = "t-2", date = now - 3 * day, meatWithdrawalUntil = now + 2 * day),
            Treatment(id = "t-3", date = now - 2 * day, milkWithdrawalUntil = now + 6 * day)
        )
        val active = EventSummary.activeWithdrawal(cow, now)
        assertEquals("t-3", active?.id)
        assertEquals(now + 6 * day, EventSummary.withdrawalEnd(active!!))
        cow.treatments = listOf(Treatment(id = "t-1", milkWithdrawalUntil = now - day))
        assertNull(EventSummary.activeWithdrawal(cow, now))
    }

    @Test
    fun daysSinceCountsWholeDaysAndNeverGoesBelowZero() {
        assertEquals(3, EventSummary.daysSince(now - 3 * day - 1000, now))
        assertEquals(0, EventSummary.daysSince(now + day, now))
    }

    // ----- the history of the animal -----

    @Test
    fun theHistoryShowsTheOpenEventsFirstAndTheTreatmentsInsideTheirEvents() {
        val cow = cow()
        val open = problem("e-1", 2)
        val closed = problem("e-2", 30, "eye").also { it.close(now - 20 * day) }
        cow.events = listOf(open, closed)
        val forOpen = Treatment(id = "t-1", date = now - day, eventIds = listOf("e-1"))
        val vaccine = Treatment(id = "t-2", type = TreatmentType.VACCINE, date = now - 10 * day)
        cow.treatments = listOf(forOpen, vaccine)

        val rows = CowHistory.build(cow, CowHistory.Filter.ALL)

        //open title, the open event with its treatment, the title of the rest, then the vaccine (10 days ago) before the closed event (30 days ago)
        assertEquals(5, rows.size)
        assertTrue((rows[0] as CowHistory.Row.Header).open)
        val openRow = rows[1] as CowHistory.Row.EventRow
        assertEquals("e-1", openRow.event.id)
        assertEquals(listOf("t-1"), openRow.treatments.map { it.id })
        assertTrue(!(rows[2] as CowHistory.Row.Header).open)
        assertEquals("t-2", (rows[3] as CowHistory.Row.TreatmentRow).treatment.id)
        assertEquals("e-2", (rows[4] as CowHistory.Row.EventRow).event.id)
    }

    @Test
    fun theHistoryOfAnAnimalWithNothingOpenHasNoTitlesAndIsOrderedByDay() {
        val cow = cow() as Mom
        cow.events = listOf(problem("e-1", 30).also { it.close(now - 25 * day) })
        cow.treatments = listOf(Treatment(id = "t-1", date = now - 3 * day))
        cow.calvings = listOf(Calving(id = "c-1", motherId = 7, calvedAt = now - 100 * day))

        val rows = CowHistory.build(cow, CowHistory.Filter.ALL)

        assertEquals(3, rows.size)
        assertTrue(rows[0] is CowHistory.Row.TreatmentRow)
        assertTrue(rows[1] is CowHistory.Row.EventRow)
        assertTrue(rows[2] is CowHistory.Row.CalvingRow)
    }

    @Test
    fun theFiltersKeepOnlyTheirKind() {
        val cow = cow() as Mom
        val open = problem("e-1", 2)
        cow.events = listOf(open)
        cow.treatments = listOf(
            Treatment(id = "t-1", date = now - day, eventIds = listOf("e-1")),
            Treatment(id = "t-2", date = now - 10 * day)
        )
        cow.calvings = listOf(Calving(id = "c-1", motherId = 7, calvedAt = now - 100 * day))

        //the treatments filter lists every treatment, also the one that is inside an event
        assertEquals(listOf("t-1", "t-2"), CowHistory.build(cow, CowHistory.Filter.TREATMENTS).map { (it as CowHistory.Row.TreatmentRow).treatment.id })
        assertEquals(listOf("c-1"), CowHistory.build(cow, CowHistory.Filter.CALVINGS).map { (it as CowHistory.Row.CalvingRow).calving.id })
        val events = CowHistory.build(cow, CowHistory.Filter.EVENTS)
        assertEquals(2, events.size)
        assertTrue(events[1] is CowHistory.Row.EventRow)
    }

    @Test
    fun aTreatmentThatPointsToAnEventOfAnotherAnimalIsARowOfItsOwn() {
        val cow = cow()
        cow.events = listOf(problem("e-1", 2))
        //a medicine for a group: it points to the events of other animals
        cow.treatments = listOf(Treatment(id = "t-1", date = now - day, animalIds = listOf(7), eventIds = listOf("e-other")))

        val rows = CowHistory.build(cow, CowHistory.Filter.ALL)

        assertTrue(rows.any { it is CowHistory.Row.TreatmentRow && it.treatment.id == "t-1" })
        assertTrue(rows.filterIsInstance<CowHistory.Row.EventRow>().single().treatments.isEmpty())
    }

    // ----- the short list of the edit window -----

    @Test
    fun theRecentListHasTheOpenEventsFirstAndThenTheLatestOfTheRest() {
        val cow = cow()
        val open = problem("e-1", 2)
        val closed = problem("e-2", 30, "eye").also { it.close(now - 20 * day) }
        cow.events = listOf(open, closed)
        cow.treatments = listOf(
            Treatment(id = "t-old", date = now - 50 * day),
            Treatment(id = "t-new", type = TreatmentType.VACCINE, date = now - 3 * day)
        )

        val recent = EventSummary.recentItems(cow, now, 3)

        //any age counts: the closed event of 20 days ago is there, the oldest treatment is cut by the limit of three
        assertEquals(3, recent.size)
        assertEquals("e-1", (recent[0] as EventSummary.Recent.OfEvent).item.event.id)
        assertEquals("t-new", (recent[1] as EventSummary.Recent.OfTreatment).treatment.id)
        val third = recent[2] as EventSummary.Recent.OfEvent
        assertEquals("e-2", third.item.event.id)
        assertEquals(EventSummary.Tone.CLOSED, third.item.tone)
    }

    @Test
    fun theRecentListOfAnAnimalWithNothingIsEmptyAndTheLimitIsKept() {
        assertTrue(EventSummary.recentItems(cow(), now, 3).isEmpty())
        val cow = cow()
        cow.treatments = (1..5).map { Treatment(id = "t-$it", date = now - it * day) }
        assertEquals(listOf("t-1", "t-2"), EventSummary.recentItems(cow, now, 2).map { (it as EventSummary.Recent.OfTreatment).treatment.id })
    }

    @Test
    fun anAnimalWithNothingHasAnEmptyHistory() {
        CowHistory.Filter.entries.forEach { assertTrue(CowHistory.build(cow(), it).isEmpty()) }
    }
}
