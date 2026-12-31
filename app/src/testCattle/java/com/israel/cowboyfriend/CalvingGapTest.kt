package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.LambingGap
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The warning of a close calving in the cattle app */
class CalvingGapTest {

    private val day = LambingGap.DAY_MILLIS
    private val now = 1_000 * day

    private fun cow(vararg calvings: Calving) = Mom(
        number = 5, number_mom = null, gender = null, image_url = null, user_id = null, comment = null, latitude = null, longitude = null,
        location_updated_at = null, last_seen_at = null, cowType = CowLabels.storedType(CowLabels.TYPE_COW), isMarkedTag = null
    ).also { it.calvings = calvings.toList() }

    @Test
    fun aCowIsWarnedUnderThreeHundredDays() {
        assertEquals(300, LambingGap.DEFAULT_DAYS)
        assertEquals(now - 299 * day, LambingGap.nearForCalf(cow(Calving(calvedAt = now - 299 * day)), now, 300))
        assertNull(LambingGap.nearForCalf(cow(Calving(calvedAt = now - 300 * day)), now, 300))
    }

    @Test
    fun aTwinOfTheSameDayIsNotWarned() {
        assertNull(LambingGap.nearForCalf(cow(Calving(calvedAt = now - day / 24)), now, 300))
    }

    //the first of the twins ended the pregnancy, so the second one is not asked about it either; a dead calf of that day is not a twin that it joins
    @Test
    fun onlyALivingCalvingOfTheSameDayIsJoined() {
        assertTrue(LambingGap.joins(cow(Calving(calvedAt = now - day / 24)), now))
        assertFalse(LambingGap.joins(cow(Calving(calvedAt = now, outcome = CalvingOutcome.DEAD)), now))
        assertFalse(LambingGap.joins(cow(), now))
    }

    @Test
    fun aLivingCalfOnTheDayOfADeadOneIsWarned() {
        assertEquals(now, LambingGap.nearForCalf(cow(Calving(calvedAt = now, outcome = CalvingOutcome.DEAD)), now, 300))
    }

    @Test
    fun anAbortionBeforeIsNotACalving() {
        assertNull(LambingGap.nearForCalf(cow(Calving(calvedAt = now - 100 * day, outcome = CalvingOutcome.ABORTED)), now, 300))
    }
}
