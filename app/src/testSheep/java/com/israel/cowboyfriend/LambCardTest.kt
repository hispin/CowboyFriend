package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.EweCard
import com.israel.cowboyfriend.UI.ewe.LambCard
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** what the card of a lamb shows (LambCard) */
class LambCardTest {

    private val day = 86_400_000L

    private fun animal(id: Int, type: String, gender: String): Cow =
        Cow.create(id, null, gender, null, null, null, null, null, null, null, type, null, false).also { it.id = id }

    private fun weighing(onDay: Int, kg: Double, kind: WeighingKind = WeighingKind.REGULAR) = Weighing(id = "w$onDay", weighedAt = onDay * day, weightKg = kg, kind = kind)

    @Test
    fun theGainIsFromTheBirthToTheLastWeighing() {
        val growth = LambCard.growth(listOf(weighing(145, 15.0), weighing(120, 9.5), weighing(100, 4.2, WeighingKind.BIRTH)))
        assertEquals(LambCard.Growth(birth = 4.2, last = 15.0, gramsPerDay = 240), growth)
    }

    //one weighing says nothing about the growth, and a birth weight is not "the last weight"
    @Test
    fun whatIsNotKnownIsNotANumber() {
        assertEquals(LambCard.Growth(4.2, null, null), LambCard.growth(listOf(weighing(100, 4.2, WeighingKind.BIRTH))))
        assertEquals(LambCard.Growth(null, 12.0, null), LambCard.growth(listOf(weighing(100, 12.0))))
        assertEquals(LambCard.Growth(null, null, null), LambCard.growth(emptyList()))
        assertEquals(-100, LambCard.growth(listOf(weighing(110, 11.0), weighing(100, 12.0))).gramsPerDay)
    }

    @Test
    fun theSiblingsAreOfTheSameLambing() {
        val ewe = animal(1, "פרה", "נקבה") as Mom
        val flock = listOf(ewe) + (2..5).map { animal(it, "עגל", "זכר") }
        ewe.calvings = listOf(Calving(motherId = 1, calvedAt = 100 * day, calfIds = listOf(2)), Calving(motherId = 1, calvedAt = 400 * day, calfIds = listOf(3, 4, 9)))
        assertEquals(listOf(4), LambCard.siblings(flock[2], ewe, flock).map { it.id })
        assertTrue(LambCard.siblings(flock[1], ewe, flock).isEmpty())
        assertTrue(LambCard.siblings(flock[4], ewe, flock).isEmpty())
        assertNull(LambCard.lambing(flock[2], null))
    }

    @Test
    fun theBirthWeightIsNotAnEventAndTheOpenProblemIsFirst() {
        val lamb = animal(2, "עגל", "נקבה")
        lamb.weighings = listOf(weighing(145, 15.0), weighing(100, 4.2, WeighingKind.BIRTH))
        lamb.events = listOf(MedicalProblem(2, 140 * day, healthIssueCode = "diarrhea"))
        val events = LambCard.events(lamb)
        assertEquals(listOf(140 * day, 145 * day), events.map { it.day })
        assertTrue(EweCard.isOpen(events[0], lamb))
    }

    //the red triangle of the list: only while something is open
    @Test
    fun theSignIsOnlyWhileSomethingIsOpen() {
        val ewe = animal(1, "פרה", "נקבה")
        assertFalse(EweCard.hasOpen(ewe))
        ewe.events = listOf(MedicalProblem(1, 100 * day, healthIssueCode = "eye"))
        assertTrue(EweCard.hasOpen(ewe))
        ewe.events = listOf(MedicalProblem(1, 100 * day, healthIssueCode = "eye").also { it.close(110 * day) })
        assertFalse(EweCard.hasOpen(ewe))
        ewe.events = listOf(Pregnancy(1, 100 * day))
        assertFalse(EweCard.hasOpen(ewe))
    }

    @Test
    fun theAgeInMonthsIsOfWholeMonths() {
        fun at(month: Int, dayOfMonth: Int) = Calendar.getInstance().apply { set(2026, month, dayOfMonth, 12, 0, 0) }.timeInMillis
        assertEquals(2, LambCard.ageMonths(at(0, 15), at(2, 15)))
        assertEquals(1, LambCard.ageMonths(at(0, 15), at(2, 14)))
        assertEquals(0, LambCard.ageMonths(at(2, 14), at(0, 15)))
    }
}
