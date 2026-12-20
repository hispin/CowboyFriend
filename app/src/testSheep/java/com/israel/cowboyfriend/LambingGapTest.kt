package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.LambingGap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

//a new lambing that is less than the days of the settings from another lambing of the ewe gets a warning (before or after it)
class LambingGapTest {

    private val day = LambingGap.DAY_MILLIS
    private val now = 1_000L * day

    @Test
    fun aLambingLessThanTheDaysBeforeIsFound() {
        assertEquals(now - 129 * day, LambingGap.near(listOf(now - 400 * day, now - 129 * day), now, 130))
    }

    @Test
    fun aLambingOfExactlyTheDaysIsFine() {
        assertNull(LambingGap.near(listOf(now - 130 * day), now, 130))
    }

    @Test
    fun aLambingAfterTheDayCountsToo() {
        assertEquals(now + 20 * day, LambingGap.near(listOf(now + 20 * day), now, 130))
    }

    @Test
    fun theNearestOneIsGiven() {
        assertEquals(now - 10 * day, LambingGap.near(listOf(now - 100 * day, now - 10 * day), now, 130))
    }

    @Test
    fun noLambingsNoWarning() {
        assertNull(LambingGap.near(emptyList(), now, 130))
    }
}
