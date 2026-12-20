package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.EweCard
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.Weighing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** what the card of a ewe shows (EweCard) */
class EweCardTest {

    private val day = 86_400_000L

    private fun animal(id: Int, type: String, gender: String, number: Int = id): Cow =
        Cow.create(number, null, gender, null, null, null, null, null, null, null, type, null, false).also { it.id = id }

    private fun ewe() = animal(1, "פרה", "נקבה", 40217) as Mom
    private fun lamb(id: Int, gender: String, dead: Boolean = false) = animal(id, "עגל", gender).also { it.isCorpse = dead }

    @Test
    fun anAbortionIsInTheTableButIsNotCounted() {
        val ewe = ewe()
        val flock = listOf(ewe, lamb(2, "זכר"), lamb(3, "נקבה", dead = true))
        ewe.calvings = listOf(
            Calving(motherId = 1, calvedAt = 100 * day, litterSize = 2, calfIds = listOf(2, 3)),
            Calving(motherId = 1, calvedAt = 300 * day, outcome = CalvingOutcome.ABORTED),
            Calving(motherId = 1, calvedAt = 500 * day, outcome = CalvingOutcome.DEAD)
        )
        ewe.num_of_calvings = 2
        assertEquals(EweCard.Summary(lambings = 2, lambs = 3, survived = 1, abortions = 1, withoutDetails = 0), EweCard.summary(ewe, flock))
        val rows = EweCard.lambings(ewe, flock)
        assertEquals(listOf(500 * day, 300 * day, 100 * day), rows.map { it.calving.calvedAt })
        assertEquals(listOf(1, 0, 2), rows.map { it.lambs })
        assertTrue(rows[1].aborted)
        assertEquals(listOf(1, 1, 1), listOf(rows[2].males, rows[2].females, rows[2].died))
        assertEquals(listOf(false, false, true), rows.map { it.isFirst })
    }

    //lambings that only their number is known: the oldest one that has a record is not her first
    @Test
    fun lambingsWithoutARecordAreCounted() {
        val ewe = ewe()
        ewe.calvings = listOf(Calving(motherId = 1, calvedAt = 100 * day, calfIds = listOf(2)))
        ewe.num_of_calvings = 4
        val summary = EweCard.summary(ewe, listOf(ewe))
        assertEquals(4, summary.lambings)
        assertEquals(3, summary.withoutDetails)
        //the lamb is not in the list any more (sold): it was born and it did not die
        assertEquals(1, summary.survived)
        assertFalse(EweCard.lambings(ewe, listOf(ewe)).single().isFirst)
    }

    @Test
    fun theOpenEventIsFirstAndTheOthersAreByDate() {
        val ewe = ewe()
        ewe.events = listOf(MedicalProblem(1, 20 * day), PregnancyCheck(1, 40 * day, CheckResult.EMPTY))
        ewe.treatments = listOf(Treatment(date = 30 * day))
        ewe.weighings = listOf(Weighing(weighedAt = 10 * day, weightKg = 60.0))
        //the open problem is first, though it is older
        assertEquals(listOf(20L, 40L, 30L, 10L), EweCard.others(ewe).map { it.day / day })
        //the problem stays open; a check never does
        assertEquals(listOf(true, false), ewe.events.map { EweCard.staysOpen(it) })
    }

    @Test
    fun theAgeIsInWholeYears() {
        fun at(year: Int, month: Int, date: Int) = Calendar.getInstance().apply { clear(); set(year, month, date) }.timeInMillis
        assertEquals(4, EweCard.ageYears(at(2021, Calendar.DECEMBER, 20), at(2026, Calendar.DECEMBER, 17)))
        assertEquals(5, EweCard.ageYears(at(2021, Calendar.DECEMBER, 17), at(2026, Calendar.DECEMBER, 17)))
        assertEquals(0, EweCard.ageYears(at(2026, Calendar.MARCH, 1), at(2026, Calendar.DECEMBER, 17)))
    }

    //a problem that was closed, and a problem of a dead ewe, do not go first
    @Test
    fun whatIsNotOpenIsByDate() {
        val ewe = ewe()
        ewe.events = listOf(MedicalProblem(1, 20 * day).also { it.close(25 * day) }, PregnancyCheck(1, 40 * day, CheckResult.UNCLEAR))
        assertEquals(listOf(40L, 20L), EweCard.others(ewe).map { it.day / day })
        ewe.events = listOf(MedicalProblem(1, 20 * day), PregnancyCheck(1, 40 * day, CheckResult.UNCLEAR))
        ewe.isCorpse = true
        assertEquals(listOf(40L, 20L), EweCard.others(ewe).map { it.day / day })
    }

    @Test
    fun theDaysOfAnOpenEventAreByTheCalendar() {
        fun at(date: Int, hour: Int) = Calendar.getInstance().apply { clear(); set(2026, Calendar.DECEMBER, date, hour, 0) }.timeInMillis
        assertEquals(0, EweCard.daysOpen(at(17, 1), at(17, 23)))
        assertEquals(1, EweCard.daysOpen(at(16, 23), at(17, 1)))
        assertEquals(5, EweCard.daysOpen(at(12, 12), at(17, 8)))
    }
}
