package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.EventStatus
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import org.json.JSONObject

/**
 * An event as a json text: this is how the events of an animal are kept on the phone (inside the json of the cow, see [CowJson]) and the
 * shape that a row of the table events is turned into before it is read (see EventRows.kt), so there is one reader for both. the
 * fields that every event has are in the object itself and the fields of one kind are in "data"; the names of the kinds and of the fields
 * are the ones of supabase/events.sql (do not change them: they are in the rows and on the phones). the dates are milliseconds
 */
object EventJson {

    //the names of the kinds, as the column type of the table events holds them
    const val MEDICAL_PROBLEM = "medical_problem"
    const val INJURY = "injury"
    const val ATTACK = "attack"
    const val DEATH = "death"
    const val PREGNANCY = "pregnancy"
    const val SUSPECTED_ABORTION = "suspected_abortion"
    //a pregnancy check and its result (supabase/pregnancy_check.sql lets the table hold it)
    const val PREGNANCY_CHECK = "pregnancy_check"

    //the name of the kind of an event
    fun typeOf(event: Event): String = when (event) {
        is MedicalProblem -> MEDICAL_PROBLEM
        is Injury -> INJURY
        is Attack -> ATTACK
        is Death -> DEATH
        is Pregnancy -> PREGNANCY
        is SuspectedAbortion -> SUSPECTED_ABORTION
        is PregnancyCheck -> PREGNANCY_CHECK
    }

    fun toJson(event: Event): JSONObject = JSONObject().apply {
        put("id", event.id ?: JSONObject.NULL)
        put("animal_id", event.animalId ?: JSONObject.NULL)
        put("type", typeOf(event))
        put("status", event.status.stored)
        put("opened_at", event.openedAt)
        put("closed_at", event.closedAt ?: JSONObject.NULL)
        put("description", event.description ?: JSONObject.NULL)
        put("latitude", event.latitude ?: JSONObject.NULL)
        put("longitude", event.longitude ?: JSONObject.NULL)
        put("recorded_by", event.recordedBy ?: JSONObject.NULL)
        put("recorded_at", event.recordedAt ?: JSONObject.NULL)
        put("data", dataOf(event))
    }

    //the fields that only the kind of the event has
    private fun dataOf(event: Event): JSONObject = JSONObject().apply {
        when (event) {
            is MedicalProblem -> {
                put("health_issue_code", event.healthIssueCode ?: JSONObject.NULL)
                put("diagnosis", event.diagnosis ?: JSONObject.NULL)
            }
            is Injury -> {
                put("body_part", event.bodyPart ?: JSONObject.NULL)
                put("cause", event.cause ?: JSONObject.NULL)
            }
            is Attack -> put("predator", event.predator ?: JSONObject.NULL)
            is Death -> {
                put("cause", event.cause ?: JSONObject.NULL)
                put("photo_url", event.photoUrl ?: JSONObject.NULL)
            }
            is Pregnancy -> {
                put("mating_date", event.matingDate ?: JSONObject.NULL)
                put("sire_id", event.sireId ?: JSONObject.NULL)
                put("expected_calving_date", event.expectedCalvingDate ?: JSONObject.NULL)
                put("confirmed_at", event.confirmedAt ?: JSONObject.NULL)
                put("ended_by_calving_id", event.endedByCalvingId ?: JSONObject.NULL)
            }
            is SuspectedAbortion -> {
                put("pregnancy_id", event.pregnancyId ?: JSONObject.NULL)
                put("confirmed", event.confirmed ?: JSONObject.NULL)
                put("calving_id", event.calvingId ?: JSONObject.NULL)
            }
            is PregnancyCheck -> put("result", event.result.stored)
        }
    }

    /**
     * the event of a json object, or null when its kind is not known (an event of a newer version of the app: it is skipped and does not
     * stop the others from being read)
     */
    fun fromJson(json: JSONObject): Event? {
        val animalId = json.intOrNull("animal_id")
        val openedAt = json.optLong("opened_at", 0L)
        val data = json.optJSONObject("data") ?: JSONObject()
        val event: Event = when (json.stringOrNull("type")) {
            MEDICAL_PROBLEM -> MedicalProblem(
                animalId, openedAt, healthIssueCode = data.stringOrNull("health_issue_code"), diagnosis = data.stringOrNull("diagnosis")
            )
            INJURY -> Injury(animalId, openedAt, bodyPart = data.stringOrNull("body_part"), cause = data.stringOrNull("cause"))
            ATTACK -> Attack(animalId, openedAt, predator = data.stringOrNull("predator"))
            DEATH -> Death(animalId, openedAt, cause = data.stringOrNull("cause"), photoUrl = data.stringOrNull("photo_url"))
            PREGNANCY -> Pregnancy(
                animalId, openedAt, matingDate = data.longOrNull("mating_date"), sireId = data.intOrNull("sire_id"),
                expectedCalvingDate = data.longOrNull("expected_calving_date")
            ).also {
                it.confirmedAt = data.longOrNull("confirmed_at")
                it.endedByCalvingId = data.stringOrNull("ended_by_calving_id")
            }
            SUSPECTED_ABORTION -> SuspectedAbortion(animalId, openedAt, pregnancyId = data.stringOrNull("pregnancy_id")).also {
                it.confirmed = if (data.isNull("confirmed")) null else data.optBoolean("confirmed")
                it.calvingId = data.stringOrNull("calving_id")
            }
            PREGNANCY_CHECK -> PregnancyCheck(animalId, openedAt, CheckResult.fromStored(data.stringOrNull("result")))
            else -> return null
        }
        event.id = json.stringOrNull("id")
        //what the event says about itself wins over what the constructor of its kind sets (a death is closed when it is made)
        event.status = EventStatus.fromStored(json.stringOrNull("status"))
        event.closedAt = json.longOrNull("closed_at")
        event.description = json.stringOrNull("description")
        event.latitude = json.doubleOrNull("latitude")
        event.longitude = json.doubleOrNull("longitude")
        event.recordedBy = json.stringOrNull("recorded_by")
        event.recordedAt = json.longOrNull("recorded_at")
        return event
    }
}
