package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.EweCard
import com.israel.cowboyfriend.UI.ewe.LambEntry
import com.israel.cowboyfriend.UI.ewe.NewLambing
import com.israel.cowboyfriend.UI.ewe.NewLambing.Problem
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.WeighingKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** what is checked in the screen of a new lambing, and the lambs that it gives (NewLambing) */
class NewLambingTest {

    private val at = 1_000_000_000_000L

    private fun lambing(vararg lambs: LambEntry) = NewLambing(at, 1, lambs.toList(), "")

    private fun ewe() = (Cow.create(40217, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom).also {
        it.id = 1
        it.groupId = "g"
    }

    @Test
    fun onlyTheSexOfALivingLambIsAMust() {
        assertEquals(1 to Problem.SEX_MISSING, lambing(LambEntry(sex = 0), LambEntry(number = "5")).problem())
        assertNull(lambing(LambEntry(sex = 0), LambEntry(dead = true)).problem())
    }

    @Test
    fun aForgottenDecimalPointAndATwiceNumberAreFound() {
        assertEquals(0 to Problem.WEIGHT_WRONG, lambing(LambEntry(sex = 0, weight = "42")).problem())
        assertEquals(0 to Problem.WEIGHT_WRONG, lambing(LambEntry(sex = 0, weight = ".")).problem())
        assertNull(lambing(LambEntry(sex = 0, weight = "4.2")).problem())
        assertEquals(1 to Problem.NUMBER_TWICE, lambing(LambEntry("7", 0), LambEntry("7", 1)).problem())
        //the number of a dead lamb is not used
        assertNull(lambing(LambEntry("7", 0), LambEntry("7", 1, dead = true)).problem())
    }

    @Test
    fun theLambsAreOneLambingOfTheEwe() {
        val ewe = ewe()
        val lambs = lambing(LambEntry("9", 1, "3", dead = true), LambEntry("4031", 0, "4.2")).animals(ewe, "a@b.c", at + 5)
        //the living lamb is first
        assertEquals(listOf(4031, null), lambs.map { it.number })
        assertEquals(listOf(false, true), lambs.map { it.isCorpse })
        assertEquals(listOf("זכר", "נקבה"), lambs.map { it.gender })
        assertTrue(lambs.all { it.momId == 1 && it.number_mom == 40217 && it.groupId == "g" && it.created_at == at })
        assertEquals(listOf(4.2, 3.0), lambs.map { it.weighings.single().weightKg })
        assertTrue(lambs.all { it.weighings.single().kind == WeighingKind.BIRTH })

        //as the app records them: the second joins the lambing of the first, and the card counts the dead one
        lambs.forEachIndexed { index, lamb ->
            lamb.id = 10 + index
            if (ewe.addCalving(Calving(motherId = 1, calvedAt = lamb.created_at!!, calfIds = listOf(lamb.id!!)))) ewe.num_of_calvings = 1
        }
        assertEquals(EweCard.Summary(lambings = 1, lambs = 2, survived = 1, abortions = 0, withoutDetails = 0), EweCard.summary(ewe, lambs + ewe))
    }

    @Test
    fun theLambsAreSeenOnTheDayOfTheLambing() {
        val day = 24 * 60 * 60 * 1000L
        //written at the lambing: seen now, with the mother
        val today = lambing(LambEntry(sex = 0)).animals(ewe(), null, at + 5).single() as Calf
        assertEquals(listOf(at + 5, at + 5), listOf(today.last_seen_at, today.with_mom))
        //written three days later, maybe at home: seen on the day of the lambing
        val late = lambing(LambEntry(sex = 0)).animals(ewe(), null, at + 3 * day).single() as Calf
        assertEquals(listOf(at, at), listOf(late.last_seen_at, late.with_mom))
    }

    @Test
    fun allDead() {
        assertTrue(lambing(LambEntry(dead = true), LambEntry(dead = true)).allDead)
        assertTrue(!lambing(LambEntry(dead = true), LambEntry(sex = 1)).allDead)
    }
}
