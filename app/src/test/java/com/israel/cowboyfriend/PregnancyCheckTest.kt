package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyChecks
import com.israel.cowboyfriend.offline.EventJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** the pregnancy check: what it changes, when it still tells about the animal, and the filters by it */
class PregnancyCheckTest {

    private val day = 86_400_000L

    private fun mom(): Mom = Cow.create(
        number = 12, number_mom = null, gender = "נקבה", image_url = "x", user_id = "u", comment = null, latitude = null,
        longitude = null, location_updated_at = null, last_seen_at = null, cowType = "פרה", with_mom = null, isMarkedTag = false
    ) as Mom

    //adds a check the way the view model does it: the effects first, then the check itself
    private fun check(cow: Mom, result: CheckResult, at: Long): PregnancyCheck {
        val check = PregnancyCheck(cow.id, at, result)
        PregnancyChecks.effects(cow, check, at, "u")
        cow.events = listOf(check) + cow.events
        return check
    }

    @Test
    fun notCheckedUntilThereIsACheck() {
        val cow = mom()
        assertNull(PregnancyChecks.current(cow))
        assertTrue(CowFilter.NOT_CHECKED.matches(cow))
        check(cow, CheckResult.UNCLEAR, 10 * day)
        assertFalse(CowFilter.NOT_CHECKED.matches(cow))
        assertTrue(CowFilter.CHECK_UNCLEAR.matches(cow))
        assertFalse(CowFilter.PREGNANT.matches(cow))
    }

    @Test
    fun pregnantOpensAPregnancyAndConfirmsIt() {
        val cow = mom()
        check(cow, CheckResult.PREGNANT, 10 * day)
        assertEquals(10 * day, cow.currentPregnancy()!!.confirmedAt)
        assertTrue(CowFilter.CHECK_PREGNANT.matches(cow))
        assertTrue(CowFilter.PREGNANT.matches(cow))
        //a second check does not open a second pregnancy
        check(cow, CheckResult.PREGNANT, 20 * day)
        assertEquals(1, cow.events.filterIsInstance<Pregnancy>().size)
    }

    @Test
    fun emptyEndsAnOpenPregnancy() {
        val cow = mom()
        cow.events = listOf(Pregnancy(null, 5 * day))
        check(cow, CheckResult.EMPTY, 40 * day)
        assertNull(cow.currentPregnancy())
        assertTrue(CowFilter.CHECK_EMPTY.matches(cow))
    }

    @Test
    fun aCheckIsOutOfDateAfterACalvingAlsoAnAbortion() {
        val cow = mom()
        check(cow, CheckResult.EMPTY, 10 * day)
        cow.calvings = listOf(Calving(motherId = 1, calvedAt = 20 * day, outcome = CalvingOutcome.ABORTED))
        assertNull(PregnancyChecks.current(cow))
        assertTrue(CowFilter.NOT_CHECKED.matches(cow))
    }

    @Test
    fun emptyIsOutOfDateOnceAPregnancyIsRecordedLater() {
        val cow = mom()
        check(cow, CheckResult.EMPTY, 10 * day)
        cow.events = listOf(Pregnancy(null, 30 * day)) + cow.events
        assertNull(PregnancyChecks.current(cow))
    }

    @Test
    fun theCheckSurvivesTheJsonOfThePhoneAndIsClosed() {
        val back = EventJson.fromJson(EventJson.toJson(PregnancyCheck(7, 10 * day, CheckResult.EMPTY))) as PregnancyCheck
        assertEquals(CheckResult.EMPTY, back.result)
        assertEquals(10 * day, back.openedAt)
        assertFalse(back.isOpen())
        assertNotNull(back.closedAt)
    }
}
