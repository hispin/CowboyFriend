package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.EweState
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** the state that the card and the list write about a ewe (EweState): "empty" only when a check found it */
class EweStateTest {

    private val day = 24 * 60 * 60 * 1000L

    private fun ewe(type: String = "פרה") =
        (Cow.create(40217, null, "נקבה", null, null, null, null, null, null, null, type, null, false) as Mom).also { it.id = 1 }

    private fun checked(result: CheckResult) = ewe().also { it.events = listOf(PregnancyCheck(1, 40 * day, result)) }

    @Test
    fun emptyIsOnlyWhatACheckFound() {
        assertEquals(EweState.EMPTY, EweState.of(checked(CheckResult.EMPTY)))
        assertEquals(EweState.UNCLEAR, EweState.of(checked(CheckResult.UNCLEAR)))
        assertEquals(EweState.NOT_CHECKED, EweState.of(ewe()))
        //a check from before her last lambing says nothing about now
        assertEquals(EweState.NOT_CHECKED, EweState.of(checked(CheckResult.EMPTY).also { it.calvings = listOf(Calving(motherId = 1, calvedAt = 50 * day)) }))
    }

    @Test
    fun aPregnantEweAndADeadOne() {
        val ewe = checked(CheckResult.UNCLEAR)
        ewe.events = listOf<com.israel.cowboyfriend.classes.Event>(Pregnancy(1, 30 * day)) + ewe.events
        assertEquals(EweState.PREGNANT, EweState.of(ewe))
        ewe.isCorpse = true
        assertEquals(EweState.DEAD, EweState.of(ewe))
    }

    @Test
    fun nothingIsSaidAboutAYoungOrANursingEweThatWasNotChecked() {
        assertNull(EweState.of(ewe("עגלת גידול")))
        assertNull(EweState.of(ewe().also { it.isNursing = true }))
        //a nursing ewe that was checked has both
        assertEquals(EweState.EMPTY, EweState.of(checked(CheckResult.EMPTY).also { it.isNursing = true }))
    }
}
