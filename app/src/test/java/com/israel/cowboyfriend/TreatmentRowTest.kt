package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.treatmentUpsertRow
import com.israel.cowboyfriend.offline.TreatmentJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The row of the table treatments that a treatment of the phone is sent as */
class TreatmentRowTest {

    private val day = 86_400_000L

    @Test
    fun aVaccineIsOneRowWithTheAnimalAndNoEvents() {
        val treatment = Treatment(id = "t-1", type = TreatmentType.VACCINE, date = 1_000 * day, productName = "Bovilis", dose = "2 ml")

        val row = treatmentUpsertRow(treatment, listOf(7))

        assertEquals("t-1", row["id"]?.jsonPrimitive?.content)
        assertEquals("vaccine", row["type"]?.jsonPrimitive?.content)
        assertEquals("Bovilis", row["product_name"]?.jsonPrimitive?.content)
        assertEquals("2 ml", row["dose"]?.jsonPrimitive?.content)
        assertEquals(listOf(7), (row["animal_ids"] as JsonArray).map { it.jsonPrimitive.int })
        //a vaccine is for no problem: the array of the events is empty (the link tables get nothing)
        assertTrue((row["event_ids"] as JsonArray).isEmpty())
    }

    @Test
    fun theAnimalIdsAreTheOnesOfTheServerAndTheEventsAreKept() {
        //the animal was made on the phone with the id -3 and is the row 41 on the server by now
        val treatment = Treatment(id = "t-2", animalIds = listOf(-3), eventIds = listOf("e-1", "e-2"))

        val row = treatmentUpsertRow(treatment, listOf(41))

        assertEquals(listOf(41), (row["animal_ids"] as JsonArray).map { it.jsonPrimitive.int })
        assertEquals(listOf("e-1", "e-2"), (row["event_ids"] as JsonArray).map { it.jsonPrimitive.content })
    }

    @Test
    fun theDatesAreTimestampsAndWhatWasNotFilledIsNull() {
        val treatment = Treatment(id = "t-3", date = 1_000 * day, nextDoseDate = 1_020 * day)

        val row = treatmentUpsertRow(treatment, listOf(7))

        //a date is a text of a timestamp, not milliseconds
        assertTrue((row["treated_at"] as JsonPrimitive).isString)
        assertTrue((row["next_dose_date"] as JsonPrimitive).isString)
        assertEquals(JsonNull, row["milk_withdrawal_until"])
        assertEquals(JsonNull, row["dose"])
        assertEquals(JsonNull, row["notes"])
        //the writer is not in the row: the database fills it with the user that sends it
        assertFalse(row.containsKey("recorded_by"))
    }

    @Test
    fun thePlaceOfTheAnimalIsSentOnlyWhenItWasWritten() {
        //without a place the row has no column location at all (a database that does not have the column yet would refuse the row)
        assertFalse(treatmentUpsertRow(Treatment(id = "t-5"), listOf(7)).containsKey("location"))

        val row = treatmentUpsertRow(Treatment(id = "t-6", location = "In the pen"), listOf(7))

        assertEquals("In the pen", row["location"]?.jsonPrimitive?.content)
    }

    @Test
    fun aTreatmentSurvivesTheTextThatTheOutboxKeepsItIn() {
        val treatment = Treatment(
            id = "t-4", type = TreatmentType.ACTION, date = 5 * day, productName = "Shearing", animalIds = listOf(9),
            eventIds = listOf("e-9"), healthIssueCode = "lameness", nextDoseDate = 30 * day, notes = "n", location = "In the pen"
        )

        val back = TreatmentJson.fromJson(TreatmentJson.toJson(treatment))

        assertEquals(treatment, back)
    }
}
