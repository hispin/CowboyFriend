package com.israel.cowboyfriend

import com.israel.cowboyfriend.DB.AnimalLinkDto
import com.israel.cowboyfriend.DB.CalfLinkDto
import com.israel.cowboyfriend.DB.CalvingRowDto
import com.israel.cowboyfriend.DB.EventLinkDto
import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.toCalving
import com.israel.cowboyfriend.global.toTreatment
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A calving with twins is one calving with two calves: how it is read from the tables and how a twin joins it */
class TwinCalvingTest {

    private val hour = 3_600_000L
    private val day = 24 * hour

    private val json = Json { ignoreUnknownKeys = true }

    private fun mom(): Mom =
        (Cow.create(7, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null) as Mom).also { it.id = 7 }

    private fun calving(calvedAt: Long, calf: Int, outcome: CalvingOutcome = CalvingOutcome.ALIVE) =
        Calving(motherId = 7, calvedAt = calvedAt, calfIds = listOf(calf), outcome = outcome)

    // ---- reading ----

    @Test
    fun aRowReadWithItsCalvesIsOneCalvingWithTwoCalves() {
        val row = json.decodeFromString(
            CalvingRowDto.serializer(),
            """{"id":"c-1","mother_id":7,"calf_id":11,"calved_at":"2026-09-03T18:41:02+00:00","difficulty":1,
               "calf_outcome":"alive","litter_size":2,"sire_id":3,"latitude":32.9,"longitude":35.7,"notes":"n",
               "calving_calves":[{"calf_id":11},{"calf_id":12}]}"""
        )
        val calving = row.toCalving()
        assertEquals(listOf(11, 12), calving.calfIds)
        assertEquals(2, calving.litterSize)
        assertTrue(calving.isMultiple())
        assertEquals(3, calving.sireId)
        assertEquals(32.9, calving.latitude!!, 0.0)
        assertEquals("n", calving.notes)
    }

    @Test
    fun aCalfThatIsInBothTheColumnAndTheLinkTableCountsOnce() {
        val calving = CalvingRowDto(mother_id = 7, calf_id = 11, calving_calves = listOf(CalfLinkDto(11))).toCalving()
        assertEquals(listOf(11), calving.calfIds)
        assertEquals(1, calving.litterSize)
    }

    @Test
    fun theLitterIsNeverSmallerThanTheKnownCalves() {
        val calving = CalvingRowDto(
            mother_id = 7, litter_size = 1, calving_calves = listOf(CalfLinkDto(11), CalfLinkDto(12), CalfLinkDto(13))
        ).toCalving()
        assertEquals(3, calving.litterSize)
    }

    @Test
    fun aRowOfTheOlderColumnsStillReadsWithoutTheNewFields() {
        val row = json.decodeFromString(CalvingRowDto.serializer(), """{"mother_id":7,"calved_at":"2026-01-01T00:00:00+00:00","difficulty":0}""")
        val calving = row.toCalving()
        assertTrue(calving.calfIds.isEmpty())
        assertEquals(1, calving.litterSize)
    }

    @Test
    fun aTreatmentIsReadWithItsAnimalsAndEventsFromTheLinkTablesAndTheArrays() {
        val row = json.decodeFromString(
            TreatmentRowDto.serializer(),
            """{"id":"t-1","type":"vaccine","treated_at":"2026-11-01T08:00:00+00:00","animal_ids":[3,4],"event_ids":[],
               "treatment_animals":[{"animal_id":4},{"animal_id":5}],"treatment_events":[{"event_id":"e-1"}]}"""
        )
        val treatment = row.toTreatment()
        assertEquals(listOf(3, 4, 5), treatment.animalIds)
        assertEquals(listOf("e-1"), treatment.eventIds)
        assertTrue(treatment.appliesTo(5))
        assertTrue(treatment.treats("e-1"))
    }

    @Test
    fun aTreatmentWithOnlyTheLinkTablesIsRead() {
        val treatment = TreatmentRowDto(
            id = "t-2", treatment_animals = listOf(AnimalLinkDto(9)), treatment_events = listOf(EventLinkDto("e-9"))
        ).toTreatment()
        assertEquals(listOf(9), treatment.animalIds)
        assertEquals(listOf("e-9"), treatment.eventIds)
    }

    // ---- a twin joins the calving ----

    @Test
    fun aFirstCalfMakesANewCalving() {
        val mom = mom()
        assertTrue(mom.addCalving(calving(10 * day, 11)))
        assertEquals(1, mom.calvings.size)
    }

    @Test
    fun aCalfOfTheSameDayJoinsTheCalvingAndItIsNotANewCalving() {
        val mom = mom()
        assertTrue(mom.addCalving(calving(10 * day, 11)))
        assertFalse(mom.addCalving(calving(10 * day + 2 * hour, 12)))
        assertEquals(1, mom.calvings.size)
        assertEquals(listOf(11, 12), mom.calvings[0].calfIds)
        assertEquals(2, mom.calvings[0].litterSize)
        assertEquals(listOf(11, 12), mom.calfIds())
    }

    @Test
    fun threeCalvesOfTheSameDayAreTriplets() {
        val mom = mom()
        mom.addCalving(calving(10 * day, 11))
        mom.addCalving(calving(10 * day, 12))
        assertFalse(mom.addCalving(calving(10 * day, 13)))
        assertEquals(3, mom.calvings[0].litterSize)
    }

    @Test
    fun aCalfOfAnotherDayIsANewCalving() {
        val mom = mom()
        mom.addCalving(calving(10 * day, 11))
        assertTrue(mom.addCalving(calving(10 * day + 13 * hour, 12)))
        assertTrue(mom.addCalving(calving(400 * day, 13)))
        assertEquals(3, mom.calvings.size)
    }

    @Test
    fun aDeadCalfNeverJoinsACalving() {
        val mom = mom()
        mom.addCalving(calving(10 * day, 11))
        assertTrue(mom.addCalving(calving(10 * day, 12, CalvingOutcome.DEAD)))
        assertEquals(2, mom.calvings.size)
    }

    @Test
    fun aTwinThatIsAddedTwiceIsCountedOnce() {
        val mom = mom()
        mom.addCalving(calving(10 * day, 11))
        mom.addCalving(calving(10 * day, 12))
        mom.addCalving(calving(10 * day, 12))
        assertEquals(listOf(11, 12), mom.calvings[0].calfIds)
        assertEquals(2, mom.calvings[0].litterSize)
    }
}
