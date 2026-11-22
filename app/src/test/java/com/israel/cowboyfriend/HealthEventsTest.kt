package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.eventUpsertRow
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The health problems of an animal are its events: the codes of the window, the changes of the events, and the rule of attention */
class HealthEventsTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun cow(): Cow =
        Cow.create(7, null, "נקבה", null, "a@b.c", null, 1.0, 2.0, null, now, "פרה", null, true).also { it.id = 7 }

    private fun ids(): () -> String { var n = 0; return { "e-" + (++n) } }

    private fun problem(code: String, id: String = "p-$code") =
        MedicalProblem(animalId = 7, openedAt = now - day, healthIssueCode = code).also { it.id = id }

    @Test
    fun theCodesAreTheOpenProblemsAndPregnancyOldestFirst() {
        val closed = problem("eye").also { it.close(now) }
        val events = listOf(
            MedicalProblem(animalId = 7, openedAt = now, healthIssueCode = "lameness"),
            Pregnancy(animalId = 7, openedAt = now - 5 * day),
            closed,
            MedicalProblem(animalId = 7, openedAt = now - 2 * day, healthIssueCode = "other:thorn")
        )
        assertEquals(listOf("pregnant", "other:thorn", "lameness"), HealthEvents.codesOf(events))
    }

    @Test
    fun anAnimalWithoutEventsGivesTheColumnAndAnAnimalWithEventsGivesTheEvents() {
        val cow = cow()
        cow.mirroredHealthIssues = listOf("eye")
        assertEquals(listOf("eye"), cow.healthIssues)
        cow.events = listOf(problem("lameness"))
        assertEquals(listOf("lameness"), cow.healthIssues)
        //every event closed: no problem, and the old column does not come back
        cow.events.forEach { it.close(now) }
        assertTrue(cow.healthIssues.isEmpty())
    }

    @Test
    fun aProblemThatWasAddedOpensAnEvent() {
        val cow = cow()
        cow.events = listOf(problem("eye"))
        val changes = HealthEvents.changes(cow, listOf("eye", "lameness"), now, "a@b.c", ids())
        assertEquals(1, changes.opened.size)
        assertTrue(changes.closed.isEmpty())
        val event = changes.opened[0] as MedicalProblem
        assertEquals("lameness", event.healthIssueCode)
        assertEquals(7, event.animalId)
        assertEquals("e-1", event.id)
        assertEquals("a@b.c", event.recordedBy)
        assertEquals(now, event.openedAt)
        assertTrue(event.isOpen())
    }

    @Test
    fun aProblemThatWasRemovedClosesItsEventAndKeepsItAsHistory() {
        val cow = cow()
        val eye = problem("eye")
        cow.events = listOf(eye, problem("lameness"))
        val changes = HealthEvents.changes(cow, listOf("lameness"), now, null, ids())
        assertTrue(changes.opened.isEmpty())
        assertEquals(listOf<Any>(eye), changes.closed)
        assertFalse(eye.isOpen())
        assertEquals(now, eye.closedAt)
        HealthEvents.apply(cow, listOf("lameness"), changes)
        assertEquals(2, cow.events.size)
        assertEquals(listOf("lameness"), cow.healthIssues)
    }

    @Test
    fun noChangeMakesNoChange() {
        val cow = cow()
        cow.events = listOf(problem("eye"))
        assertTrue(HealthEvents.changes(cow, listOf("eye"), now, null, ids()).isEmpty())
    }

    @Test
    fun pregnantOpensAPregnancyAndRemovingItEndsIt() {
        val cow = cow()
        val opened = HealthEvents.changes(cow, listOf("pregnant"), now, null, ids())
        assertTrue(opened.opened[0] is Pregnancy)
        HealthEvents.apply(cow, listOf("pregnant"), opened)
        assertTrue(com.israel.cowboyfriend.classes.Mom::class.java.isInstance(cow))
        assertEquals(listOf("pregnant"), cow.healthIssues)

        val ended = HealthEvents.changes(cow, emptyList(), now + day, null, ids())
        val pregnancy = ended.closed[0] as Pregnancy
        assertFalse(pregnancy.isOpen())
        assertEquals(now + day, pregnancy.closedAt)
        HealthEvents.apply(cow, emptyList(), ended)
        assertTrue(cow.healthIssues.isEmpty())
    }

    @Test
    fun anAnimalThatHasOnlyTheColumnMovesItsProblemsToEventsOnTheFirstEdit() {
        val cow = cow()
        cow.mirroredHealthIssues = listOf("eye", "lameness")
        //the window chooses what it showed (the two problems), and one more
        val changes = HealthEvents.changes(cow, listOf("eye", "lameness", "bloat"), now, null, ids())
        assertEquals(3, changes.opened.size)
        HealthEvents.apply(cow, listOf("eye", "lameness", "bloat"), changes)
        assertEquals(3, cow.events.size)
        assertEquals(setOf("eye", "lameness", "bloat"), cow.healthIssues.toSet())
    }

    @Test
    fun aProblemThatWasTakenOffAnAnimalWithOnlyTheColumnDoesNotComeBack() {
        val cow = cow()
        cow.mirroredHealthIssues = listOf("eye")
        val changes = HealthEvents.changes(cow, emptyList(), now, null, ids())
        assertTrue(changes.isEmpty())
        HealthEvents.apply(cow, emptyList(), changes)
        //there are no events, so the copy of the column is what is shown, and it was set to the new list
        assertTrue(cow.healthIssues.isEmpty())
    }

    @Test
    fun theTextOfOtherThatChangedClosesTheOldEventAndOpensANewOne() {
        val cow = cow()
        cow.events = listOf(problem("other:thorn"))
        val changes = HealthEvents.changes(cow, listOf("other:splinter"), now, null, ids())
        assertEquals(1, changes.opened.size)
        assertEquals(1, changes.closed.size)
        assertEquals("other:splinter", (changes.opened[0] as MedicalProblem).healthIssueCode)
    }

    @Test
    fun aTreatedProblemDoesNotNeedAttentionAndAnUntreatedOneDoes() {
        val cow = cow()
        cow.events = listOf(problem("lameness", id = "e-9"))
        assertTrue(cow.hasHealthProblem())
        assertTrue("health_issue" in CowIssues.of(cow, now))
        //a treatment that points to the event: the animal is in treatment, not a problem that nobody looks at
        cow.treatments = listOf(Treatment(id = "t-1", eventIds = listOf("e-9")))
        assertFalse(cow.hasHealthProblem())
        assertFalse("health_issue" in CowIssues.of(cow, now))
        //the problem is still open and still shown as a code
        assertEquals(listOf("lameness"), cow.healthIssues)
    }

    @Test
    fun aPregnancyIsNotAHealthProblem() {
        val cow = cow()
        cow.events = listOf(Pregnancy(animalId = 7))
        assertFalse(cow.hasHealthProblem())
        assertFalse("health_issue" in CowIssues.of(cow, now))
        assertEquals(listOf("pregnant"), cow.healthIssues)
    }

    @Test
    fun theColumnIsStillTheRuleForAnAnimalWithoutEvents() {
        val cow = cow()
        cow.mirroredHealthIssues = listOf("pregnant")
        assertFalse(cow.hasHealthProblem())
        cow.mirroredHealthIssues = listOf("pregnant", "lameness")
        assertTrue(cow.hasHealthProblem())
    }

    @Test
    fun aSuspectedAbortionNeedsEventAttentionButIsNotAHealthProblemOfTheColumn() {
        val cow = cow()
        cow.events = listOf(SuspectedAbortion(animalId = 7))
        assertTrue(cow.needsEventAttention())
        assertFalse(cow.hasHealthProblem())
    }

    @Test
    fun theRowForTheServerHasTheKindTheStatusAndTheData() {
        val event = problem("lameness", id = "e-5").also { it.description = "limping"; it.close(now) }
        val row = eventUpsertRow(event, 99)
        assertEquals("e-5", row["id"]!!.jsonPrimitive.content)
        assertEquals("99", row["animal_id"]!!.jsonPrimitive.content)
        assertEquals("medical_problem", row["type"]!!.jsonPrimitive.content)
        assertEquals("closed", row["status"]!!.jsonPrimitive.content)
        assertEquals("limping", row["description"]!!.jsonPrimitive.content)
        assertEquals("lameness", row["data"]!!.jsonObject["health_issue_code"]!!.jsonPrimitive.content)
        assertTrue(row["opened_at"]!!.jsonPrimitive.content.contains("T"))
        assertNull(row["latitude"]!!.jsonPrimitive.content.takeIf { it != "null" })
    }
}
