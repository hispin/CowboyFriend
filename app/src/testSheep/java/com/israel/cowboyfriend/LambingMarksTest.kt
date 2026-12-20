package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.ewe.LambingMarks
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import org.junit.Assert.assertEquals
import org.junit.Test

/** which lambings are on the map (LambingMarks.recent) */
class LambingMarksTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    private fun calving(daysAgo: Int, outcome: CalvingOutcome = CalvingOutcome.ALIVE, place: Double? = 32.0) =
        Calving(id = "$daysAgo-$outcome", calvedAt = now - daysAgo * day, outcome = outcome, latitude = place, longitude = place)

    @Test
    fun onlyRecentLambingsWithAPlaceAreOnTheMap() {
        val ewe = Cow.create(1, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom
        ewe.calvings = listOf(
            calving(1), calving(2, CalvingOutcome.DEAD), calving(3, CalvingOutcome.ABORTED), calving(4, place = null), calving(LambingMarks.DAYS), calving(LambingMarks.DAYS + 1)
        )
        assertEquals(listOf("1-ALIVE", "2-DEAD", "${LambingMarks.DAYS}-ALIVE"), LambingMarks.recent(listOf(ewe), now).map { it.calving.id })
    }
}
