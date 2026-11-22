package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.EventStatus
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.displayKey
import com.israel.cowboyfriend.offline.CowJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The events of an animal: the rules of "needs attention", the treatment link, the pregnancy */
class EventTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun problem(id: String? = "e-1"): MedicalProblem =
        MedicalProblem(animalId = 7, openedAt = now, healthIssueCode = "lameness").also { it.id = id }

    @Test
    fun anOpenProblemThatIsNotTreatedNeedsAttention() {
        val event = problem()
        assertTrue(event.isProblem())
        assertTrue(event.isOpen())
        assertFalse(event.isTreated(emptyList()))
        assertTrue(event.needsAttention(emptyList()))
    }

    @Test
    fun aTreatedProblemIsOpenButDoesNotNeedAttention() {
        val event = problem()
        val treatment = Treatment(eventIds = listOf("e-1"))
        assertTrue(event.isTreated(listOf(treatment)))
        assertTrue(event.isOpen())
        assertFalse(event.needsAttention(listOf(treatment)))
    }

    @Test
    fun aTreatmentOfAnotherEventDoesNotCount() {
        assertFalse(problem().isTreated(listOf(Treatment(eventIds = listOf("other")))))
        //an event that was not saved has no id, so nothing treats it
        assertFalse(problem(id = null).isTreated(listOf(Treatment(eventIds = listOf("e-1")))))
    }

    @Test
    fun aClosedProblemDoesNotNeedAttention() {
        val event = problem()
        event.close(now + day)
        assertEquals(EventStatus.CLOSED, event.status)
        assertEquals(now + day, event.closedAt)
        assertFalse(event.needsAttention(emptyList()))
    }

    @Test
    fun anInjuryAndAnAttackAreProblemsLikeAMedicalProblem() {
        assertTrue(Injury(animalId = 1, bodyPart = "leg").needsAttention(emptyList()))
        assertTrue(Attack(animalId = 1, predator = "wolf").needsAttention(emptyList()))
        assertTrue(Injury().isProblem())
        assertTrue(Attack().isProblem())
    }

    @Test
    fun aDeathIsClosedWhenItIsMadeAndIsNotAProblem() {
        val death = Death(animalId = 3, diedAt = now, cause = "wolf")
        assertFalse(death.isOpen())
        assertEquals(now, death.closedAt)
        assertEquals(now, death.openedAt)
        assertFalse(death.isProblem())
        assertFalse(death.needsAttention(emptyList()))
    }

    @Test
    fun aSuspectedAbortionNeedsAttentionWhileItIsOpenEvenWithATreatment() {
        val event = SuspectedAbortion(animalId = 7).also { it.id = "s-1" }
        assertFalse(event.isProblem())
        assertTrue(event.needsAttention(emptyList()))
        assertTrue(event.needsAttention(listOf(Treatment(eventIds = listOf("s-1")))))
    }

    @Test
    fun aConfirmedAbortionPointsToItsCalvingAndAClosedSuspicionDoesNotNeedAttention() {
        val confirmed = SuspectedAbortion(animalId = 7)
        confirmed.confirm("c-1", now)
        assertEquals(true, confirmed.confirmed)
        assertEquals("c-1", confirmed.calvingId)
        assertFalse(confirmed.needsAttention(emptyList()))

        val ruledOut = SuspectedAbortion(animalId = 7)
        ruledOut.ruleOut(now)
        assertEquals(false, ruledOut.confirmed)
        assertFalse(ruledOut.isOpen())
    }

    @Test
    fun aPregnancyIsNotAProblemAndEndsWithACalving() {
        val pregnancy = Pregnancy(animalId = 7, openedAt = now, matingDate = now)
        assertFalse(pregnancy.isProblem())
        assertFalse(pregnancy.needsAttention(emptyList()))
        assertTrue(pregnancy.isOpen())
        pregnancy.end("c-9", now + 280 * day)
        assertFalse(pregnancy.isOpen())
        assertEquals("c-9", pregnancy.endedByCalvingId)
    }

    @Test
    fun theDaysToTheExpectedCalvingAndTheWarningBeforeIt() {
        val pregnancy = Pregnancy(animalId = 7, expectedCalvingDate = now + 10 * day)
        assertEquals(10, pregnancy.daysToCalving(now))
        assertFalse(pregnancy.isCalvingNear(7, now))
        assertTrue(pregnancy.isCalvingNear(10, now))
        //a late calving is still near
        assertTrue(pregnancy.isCalvingNear(7, now + 15 * day))
        assertEquals(-5, pregnancy.daysToCalving(now + 15 * day))
        //no expected day, no warning
        assertNull(Pregnancy().daysToCalving(now))
        assertFalse(Pregnancy().isCalvingNear(100, now))
        //a pregnancy that ended gives no warning
        pregnancy.end(null, now)
        assertFalse(pregnancy.isCalvingNear(100, now))
    }

    @Test
    fun theExpectedDayIsWorkedOutFromTheMating() {
        assertEquals(now + 283 * day, Pregnancy.expectedFrom(now, Pregnancy.CATTLE_GESTATION_DAYS))
        assertEquals(now + 147 * day, Pregnancy.expectedFrom(now, Pregnancy.SHEEP_GESTATION_DAYS))
    }

    private fun mom(): Mom =
        Cow.create(7, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null).also { it.id = 7 } as Mom

    @Test
    fun aMomIsPregnantWhileAPregnancyIsOpen() {
        val mom = mom()
        assertFalse(mom.isPregnant())
        assertNull(mom.expectedCalvingDate())
        val pregnancy = Pregnancy(animalId = 7, expectedCalvingDate = now + 30 * day)
        mom.events = listOf(pregnancy)
        assertTrue(mom.isPregnant())
        assertEquals(now + 30 * day, mom.expectedCalvingDate())
        pregnancy.end(null, now)
        assertFalse(mom.isPregnant())
    }

    @Test
    fun anAnimalNeedsEventAttentionFromItsEvents() {
        val mom = mom()
        assertFalse(mom.needsEventAttention())
        mom.events = listOf(Pregnancy(animalId = 7), problem())
        assertTrue(mom.needsEventAttention())
        assertTrue(mom.needsEventAttention(emptyList()))
        assertFalse(mom.needsEventAttention(listOf(Treatment(eventIds = listOf("e-1")))))
        assertEquals(2, mom.openEvents().size)
    }

    @Test
    fun theEventsSurviveAConversionAndChangeTheKeyOfTheCard() {
        val mom = mom()
        val before = mom.displayKey()
        mom.events = listOf(problem())
        assertFalse(before == mom.displayKey())
        val converted = mom.convertTo("מבכירה")
        assertEquals(1, converted.events.size)
    }

    // ---- hasCalved, isHeifer, weaning and the mothers that raise a calf ----

    @Test
    fun aMomThatNeverCalvedIsAHeiferAndStaysAMomAfterTheFirstCalving() {
        val mom = mom()
        assertFalse(mom.hasCalved())
        assertTrue(mom.isHeifer())
        mom.num_of_calvings = 1
        assertTrue(mom.hasCalved())
        assertFalse(mom.isHeifer())
        assertTrue(mom is Mom)
    }

    @Test
    fun theCalvingsOfTheListAndBeforeArrivalCountForHasCalved() {
        val bought = mom()
        bought.calvingsBeforeArrival = 2
        assertTrue(bought.hasCalved())
        assertFalse(bought.isHeifer())
        val withList = mom()
        withList.calvings = listOf(com.israel.cowboyfriend.classes.Calving(motherId = 7))
        assertTrue(withList.hasCalved())
    }

    private fun calf(id: Int, momId: Int?, weaned: Long? = null, dead: Boolean = false): Calf {
        val calf = Cow.create(id, null, "זכר", null, null, null, null, null, null, null, "עגל", null, null) as Calf
        calf.id = id
        calf.momId = momId
        calf.weanedAt = weaned
        calf.isCorpse = dead
        return calf
    }

    @Test
    fun aCalfIsWeanedWhenItHasAWeaningDay() {
        assertFalse(calf(1, 7).isWeaned())
        assertTrue(calf(1, 7, weaned = now).isWeaned())
    }

    @Test
    fun aMotherIsRaisingACalfWhileALivingCalfThatIsNotWeanedPointsToHer() {
        val animals = listOf(
            mom().also { it.id = 7 },
            calf(11, momId = 7),
            calf(12, momId = 8, weaned = now),
            calf(13, momId = 9, dead = true),
            calf(14, momId = null)
        )
        assertEquals(setOf(7), Mom.nursingMotherIds(animals))
    }

    @Test
    fun theStateEndsByItselfWhenTheLastCalfIsWeanedOrDies() {
        val calf = calf(11, momId = 7)
        assertEquals(setOf(7), Mom.nursingMotherIds(listOf(calf)))
        calf.weanedAt = now
        assertTrue(Mom.nursingMotherIds(listOf(calf)).isEmpty())
        calf.weanedAt = null
        calf.isCorpse = true
        assertTrue(Mom.nursingMotherIds(listOf(calf)).isEmpty())
    }

    @Test
    fun twoCalvesOfOneMotherCountOnce() {
        assertEquals(setOf(7), Mom.nursingMotherIds(listOf(calf(11, 7), calf(12, 7))))
    }

    @Test
    fun theWeaningDaySurvivesTheJsonOfThePhoneAndAConversionKeepsOnlyForACalf() {
        val calf = calf(11, momId = 7, weaned = 5_000L)
        val back = CowJson.fromJson(JSONObject(CowJson.toJson(calf).toString())) as Calf
        assertEquals(5_000L, back.weanedAt)
        //a calf that becomes a cow has no weaning day (it is not a calf any more)
        assertTrue(calf.convertTo("פרה") is Mom)
    }
}
