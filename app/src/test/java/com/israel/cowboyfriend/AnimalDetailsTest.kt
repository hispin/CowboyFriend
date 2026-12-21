package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.viewmodel.AnimalDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** which columns the form of the basic details sends (AnimalDetails): only what was changed */
class AnimalDetailsTest {

    private fun cow() = Cow.create(12, null, "נקבה", null, null, null, 32.0, 35.0, 5L, null, "עגל", null, false).also { it.created_at = 1_000_000L }

    @Test
    fun nothingThatWasNotChangedIsSent() {
        val cow = cow()
        assertEquals(0, AnimalDetails.of(cow).applyTo(cow, 9L).length())
        assertEquals(5L, cow.location_updated_at)
    }

    @Test
    fun theChangedFieldsAreSentAndAreOnTheAnimal() {
        val cow = cow().also { it.birthDateEstimated = true }
        val fields = AnimalDetails.of(cow).copy(number = 13, bornAt = 2_000_000L, breed = "דורפר", place = 31.5 to 34.5).applyTo(cow, 9L)
        assertEquals(setOf("number", "created_at", "birth_date_estimated", "breed", "latitude", "longitude", "location_updated_at"), fields.keys().asSequence().toSet())
        assertEquals(13, cow.number)
        assertEquals(2_000_000L, cow.created_at)
        assertEquals(9L, cow.location_updated_at)
        assertEquals(31.5, cow.latitude!!, 0.0)
    }

    @Test
    fun aNumberIsNotTakenAwayAndABreedIs() {
        val cow = cow().also { it.breed = "סאפוק" }
        val fields = AnimalDetails.of(cow).copy(number = null, breed = null).applyTo(cow, 9L)
        assertEquals(12, cow.number)
        assertNull(cow.breed)
        assertEquals(listOf("breed"), fields.keys().asSequence().toList())
    }

    @Test
    fun theGovernmentNumberIsFixedAndTakenOff() {
        val cow = cow().also { it.electronicTag = "4588214" }
        assertEquals(0, AnimalDetails.of(cow).copy(governmentNumber = " 4588214 ").applyTo(cow, 9L).length())
        assertEquals("4961228", AnimalDetails.of(cow).copy(governmentNumber = "4961228").applyTo(cow, 9L).getString("electronic_tag"))
        assertEquals(true, AnimalDetails.of(cow).copy(governmentNumber = "").applyTo(cow, 9L).isNull("electronic_tag"))
        assertNull(cow.electronicTag)
    }

    @Test
    fun theCalvingsWithoutARecordAreCorrected() {
        val mom = Cow.create(12, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, false) as Mom
        mom.num_of_calvings = 4
        mom.calvings = listOf(Calving(calvedAt = 5L))
        assertEquals(3, mom.calvingsWithoutRecord())
        assertEquals(0, AnimalDetails.of(mom).copy(calvingsBefore = 3).applyTo(mom, 9L).length())
        //a bought one: both numbers are corrected, so the count goes down too
        mom.calvingsBeforeArrival = 3
        val fields = AnimalDetails.of(mom).copy(calvingsBefore = 1).applyTo(mom, 9L)
        assertEquals(2, fields.getInt("num_of_calvings"))
        assertEquals(1, fields.getInt("calvings_before_arrival"))
        assertEquals(1, mom.calvingsWithoutRecord())
    }
}
