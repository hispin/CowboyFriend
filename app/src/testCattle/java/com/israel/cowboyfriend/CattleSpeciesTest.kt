package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.species.Species
import org.junit.Assert.assertEquals
import org.junit.Test

//the cattle app keeps the numbers it had before there were two apps (this test runs for the cattle variants only)
class CattleSpeciesTest {

    @Test
    fun theNumbersOfTheCattle() {
        assertEquals(3, Species.ADULT_AGE_YEARS)
        assertEquals(3, CowStages.COW_AGE_YEARS)
        assertEquals(283, Species.GESTATION_DAYS)
        assertEquals(25, Species.MAX_AGE_YEARS)
        assertEquals(5000.0, Weighings.MAX_KG, 0.0)
    }
}
