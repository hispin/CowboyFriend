package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.species.Species
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

//the numbers of the sheep app, by the document "טבלת מעברים כבשים" (this test runs for the sheep variants only)
class SheepSpeciesTest {

    @Test
    fun theNumbersOfTheSheep() {
        assertEquals(2, Species.ADULT_AGE_YEARS)
        assertEquals(2, CowStages.COW_AGE_YEARS)
        assertEquals(147, Species.GESTATION_DAYS)
        assertEquals(15, Species.MAX_AGE_YEARS)
        assertEquals(250.0, Weighings.MAX_KG, 0.0)
        //a weight of cattle is refused
        assertNull(Weighings.parseKg("300"))
    }
}
