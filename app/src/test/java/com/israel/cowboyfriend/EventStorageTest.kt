package com.israel.cowboyfriend

import com.israel.cowboyfriend.DB.EventRowDto
import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.EventStatus
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.CowListMerge
import com.israel.cowboyfriend.global.toEvent
import com.israel.cowboyfriend.global.toTreatment
import com.israel.cowboyfriend.offline.CowJson
import com.israel.cowboyfriend.offline.EventJson
import com.israel.cowboyfriend.offline.TreatmentJson
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The events and the treatments on the phone (json) and from the rows of the tables */
class EventStorageTest {

    private fun roundTrip(event: com.israel.cowboyfriend.classes.Event) =
        EventJson.fromJson(JSONObject(EventJson.toJson(event).toString()))!!

    @Test
    fun aMedicalProblemSurvivesTheJson() {
        val event = MedicalProblem(animalId = 7, openedAt = 1_000L, healthIssueCode = "lameness", diagnosis = "hoof").also {
            it.id = "e-1"; it.description = "limping"; it.latitude = 32.9; it.longitude = 35.7; it.recordedBy = "a@b.c"; it.recordedAt = 2_000L
        }
        val back = roundTrip(event) as MedicalProblem
        assertEquals("e-1", back.id)
        assertEquals(7, back.animalId)
        assertEquals(1_000L, back.openedAt)
        assertEquals("lameness", back.healthIssueCode)
        assertEquals("hoof", back.diagnosis)
        assertEquals("limping", back.description)
        assertEquals(32.9, back.latitude!!, 0.0)
        assertEquals("a@b.c", back.recordedBy)
        assertEquals(2_000L, back.recordedAt)
        assertTrue(back.isOpen())
    }

    @Test
    fun everyKindSurvivesTheJson() {
        assertEquals("leg", (roundTrip(Injury(animalId = 1, bodyPart = "leg", cause = "fence")) as Injury).bodyPart)
        assertEquals("wolf", (roundTrip(Attack(animalId = 1, predator = "wolf")) as Attack).predator)
        val preg = Pregnancy(animalId = 1, matingDate = 5L, sireId = 3, expectedCalvingDate = 9L).also {
            it.confirmedAt = 6L; it.end("c-1", 10L)
        }
        val pregBack = roundTrip(preg) as Pregnancy
        assertEquals(5L, pregBack.matingDate)
        assertEquals(3, pregBack.sireId)
        assertEquals(9L, pregBack.expectedCalvingDate)
        assertEquals(6L, pregBack.confirmedAt)
        assertEquals("c-1", pregBack.endedByCalvingId)
        assertFalse(pregBack.isOpen())
        assertEquals(10L, pregBack.closedAt)
        val abortion = SuspectedAbortion(animalId = 1, pregnancyId = "p-1").also { it.confirm("c-2", 11L) }
        val abortionBack = roundTrip(abortion) as SuspectedAbortion
        assertEquals("p-1", abortionBack.pregnancyId)
        assertEquals(true, abortionBack.confirmed)
        assertEquals("c-2", abortionBack.calvingId)
        assertFalse(abortionBack.isOpen())
    }

    @Test
    fun aSuspicionThatIsNotDecidedStaysNotDecided() {
        val back = roundTrip(SuspectedAbortion(animalId = 1)) as SuspectedAbortion
        assertNull(back.confirmed)
        assertTrue(back.isOpen())
    }

    @Test
    fun aDeathStaysClosedWithItsDay() {
        val back = roundTrip(Death(animalId = 4, diedAt = 3_000L, cause = "wolf", photoUrl = "u")) as Death
        assertEquals("wolf", back.cause)
        assertEquals("u", back.photoUrl)
        assertFalse(back.isOpen())
        assertEquals(3_000L, back.closedAt)
    }

    @Test
    fun anEventOfAnUnknownKindIsSkipped() {
        val json = EventJson.toJson(MedicalProblem(animalId = 1))
        json.put("type", "from_a_newer_version")
        assertNull(EventJson.fromJson(json))
    }

    @Test
    fun aRowOfTheTableBecomesAnEvent() {
        val data = Json.parseToJsonElement("""{"health_issue_code":"lameness","diagnosis":"hoof"}""") as JsonObject
        val row = EventRowDto(
            id = "e-9", animal_id = 7, type = "medical_problem", status = "open", opened_at = "2026-11-01T08:00:00+00:00",
            description = "limping", data = data, recorded_by = "a@b.c", created_at = "2026-11-01T09:00:00+00:00"
        )
        val event = row.toEvent() as MedicalProblem
        assertEquals("e-9", event.id)
        assertEquals(7, event.animalId)
        assertEquals("lameness", event.healthIssueCode)
        assertEquals("hoof", event.diagnosis)
        assertTrue(event.openedAt > 0L)
        assertTrue(event.isOpen())
        assertTrue(event.recordedAt!! > event.openedAt)
    }

    @Test
    fun aRowOfAClosedPregnancyKeepsItsEnd() {
        val data = Json.parseToJsonElement("""{"mating_date":100,"expected_calving_date":383,"ended_by_calving_id":"c-5"}""") as JsonObject
        val row = EventRowDto(
            id = "p-1", animal_id = 7, type = "pregnancy", status = "closed", opened_at = "2026-01-01T00:00:00+00:00",
            closed_at = "2026-10-10T00:00:00+00:00", data = data
        )
        val pregnancy = row.toEvent() as Pregnancy
        assertEquals(EventStatus.CLOSED, pregnancy.status)
        assertEquals(100L, pregnancy.matingDate)
        assertEquals(383L, pregnancy.expectedCalvingDate)
        assertEquals("c-5", pregnancy.endedByCalvingId)
        assertNotNull(pregnancy.closedAt)
    }

    @Test
    fun aRowWithoutDataIsStillRead() {
        val event = EventRowDto(id = "a-1", animal_id = 2, type = "attack").toEvent() as Attack
        assertNull(event.predator)
        assertTrue(event.isOpen())
    }

    @Test
    fun aRowOfTheTreatmentsBecomesATreatment() {
        val row = TreatmentRowDto(
            id = "t-1", type = "vaccine", treated_at = "2026-11-01T08:00:00+00:00", product_name = "X", dose = "2 ml",
            animal_ids = listOf(3, 4, 5), group_id = "g-1", event_ids = listOf("e-1"), next_dose_date = "2026-12-01T00:00:00+00:00",
            reminder_days_before = 3, meat_withdrawal_until = "2026-11-20T00:00:00+00:00", cost = 120.5, recorded_by = "a@b.c"
        )
        val treatment = row.toTreatment()
        assertEquals("t-1", treatment.id)
        assertEquals(TreatmentType.VACCINE, treatment.type)
        assertEquals(listOf(3, 4, 5), treatment.animalIds)
        assertEquals(listOf("e-1"), treatment.eventIds)
        assertTrue(treatment.isForGroup())
        assertTrue(treatment.treats("e-1"))
        assertEquals(3, treatment.reminderDaysBefore)
        assertTrue(treatment.nextDoseDate!! > treatment.date)
        assertTrue(treatment.meatWithdrawalUntil != null && treatment.milkWithdrawalUntil == null)
        assertEquals(120.5, treatment.cost!!, 0.0)
    }

    @Test
    fun theListOfTheTreatmentsSurvivesTheTextOfThePhone() {
        val list = listOf(
            Treatment(id = "t-1", type = TreatmentType.ACTION, date = 5L, animalIds = listOf(1, 2), eventIds = listOf("e-1"), notes = "n"),
            Treatment(id = "t-2", date = 6L, productName = "Y", treatedUntil = 9L)
        )
        assertEquals(list, TreatmentJson.listFromText(TreatmentJson.listToText(list)))
        assertTrue(TreatmentJson.listFromText(null).isEmpty())
        //a text that cannot be read is an empty list and not a crash
        assertTrue(TreatmentJson.listFromText("not json").isEmpty())
    }

    @Test
    fun theEventsSurviveTheJsonOfTheCow() {
        val mom = Cow.create(7, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null) as Mom
        mom.id = 7
        mom.events = listOf(
            Pregnancy(animalId = 7, matingDate = 5L, expectedCalvingDate = 9L),
            MedicalProblem(animalId = 7, healthIssueCode = "lameness").also { it.id = "e-1" }
        )
        val back = CowJson.fromJson(JSONObject(CowJson.toJson(mom).toString()))
        assertEquals(2, back.events.size)
        assertTrue(back.events[0] is Pregnancy)
        assertTrue((back as Mom).isPregnant())
        assertEquals("e-1", back.events[1].id)
    }

    @Test
    fun aCowSavedBeforeTheEventsExistedHasNone() {
        val json = CowJson.toJson(Cow.create(7, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, null))
        json.remove("events")
        assertTrue(CowJson.fromJson(json).events.isEmpty())
    }

    @Test
    fun theEventsAreKeptWhenAChangeFromTheServerReplacesTheCow() {
        val old = Cow.create(7, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null).also {
            it.id = 7
            it.events = listOf(MedicalProblem(animalId = 7))
        }
        val incoming = Cow.create(7, null, "נקבה", null, "a@b.c", "new comment", null, null, null, null, "פרה", null, null).also { it.id = 7 }
        val result = CowListMerge.upsert(listOf(old), incoming)!!
        assertEquals(1, result[0].events.size)
    }
}
