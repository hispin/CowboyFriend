package com.israel.cowboyfriend.global

import com.israel.cowboyfriend.DB.EventRowDto
import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.offline.EventJson
import com.israel.cowboyfriend.offline.TreatmentJson
import org.json.JSONArray
import org.json.JSONObject

/**
 * a row of the table events as an [Event]: the row is put into the shape of [EventJson] (the dates turned into milliseconds) and read by
 * it, so the phone and the server are read by the same code. null for a kind of event that this version does not know
 */
fun EventRowDto.toEvent(): Event? = EventJson.fromJson(JSONObject().apply {
    put("id", id ?: JSONObject.NULL)
    put("animal_id", animal_id)
    put("type", type)
    put("status", status ?: JSONObject.NULL)
    //an event without a day is shown at the time it was saved (and never at 0)
    put("opened_at", parseTimestampMillis(opened_at) ?: parseTimestampMillis(created_at) ?: 0L)
    put("closed_at", parseTimestampMillis(closed_at) ?: JSONObject.NULL)
    put("description", description ?: JSONObject.NULL)
    put("latitude", latitude ?: JSONObject.NULL)
    put("longitude", longitude ?: JSONObject.NULL)
    put("recorded_by", recorded_by ?: JSONObject.NULL)
    put("recorded_at", parseTimestampMillis(created_at) ?: JSONObject.NULL)
    //the data of the kind: the json object of the column, read by the reader of org.json
    put("data", data?.let { JSONObject(it.toString()) } ?: JSONObject())
})

//a row of the table treatments as a [Treatment]
fun TreatmentRowDto.toTreatment(): Treatment = TreatmentJson.fromJson(JSONObject().apply {
    put("id", id ?: JSONObject.NULL)
    put("type", type ?: JSONObject.NULL)
    put("treated_at", parseTimestampMillis(treated_at) ?: 0L)
    put("product_name", product_name ?: JSONObject.NULL)
    put("dose", dose ?: JSONObject.NULL)
    put("batch_number", batch_number ?: JSONObject.NULL)
    //the animals and the events: the link tables and the older arrays are put together, each id once
    put("animal_ids", JSONArray((animal_ids + treatment_animals.map { it.animal_id }).distinct()))
    put("group_id", group_id ?: JSONObject.NULL)
    put("reason", reason ?: JSONObject.NULL)
    put("health_issue_code", health_issue_code ?: JSONObject.NULL)
    put("event_ids", JSONArray((event_ids + treatment_events.map { it.event_id }).distinct()))
    put("administered_by", administered_by ?: JSONObject.NULL)
    put("treated_until", parseTimestampMillis(treated_until) ?: JSONObject.NULL)
    put("next_dose_date", parseTimestampMillis(next_dose_date) ?: JSONObject.NULL)
    put("reminder_days_before", reminder_days_before ?: JSONObject.NULL)
    put("milk_withdrawal_until", parseTimestampMillis(milk_withdrawal_until) ?: JSONObject.NULL)
    put("meat_withdrawal_until", parseTimestampMillis(meat_withdrawal_until) ?: JSONObject.NULL)
    put("cost", cost ?: JSONObject.NULL)
    put("notes", notes ?: JSONObject.NULL)
    put("location", location ?: JSONObject.NULL)
    put("recorded_by", recorded_by ?: JSONObject.NULL)
    put("recorded_at", parseTimestampMillis(created_at) ?: JSONObject.NULL)
})

/**
 * the row of the table treatments for a treatment that is sent to the server: the same fields that [toTreatment] reads, with the dates as
 * timestamptz texts. [animalServerIds] are the ids of the animals on the server (an animal may have had an id that only the phone knew when the
 * treatment was made). the link tables treatment_animals and treatment_events are filled by the database from the two arrays (a trigger, see
 * supabase/herd_model_v2.sql). the writer is not in it: the database fills recorded_by with the user that sends it
 */
fun treatmentUpsertRow(treatment: Treatment, animalServerIds: List<Int>): kotlinx.serialization.json.JsonObject {
    fun text(value: String?) = value?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull
    fun day(value: Long?) = value?.let { kotlinx.serialization.json.JsonPrimitive(com.israel.cowboyfriend.offline.LocalSummary.isoOf(it)) }
        ?: kotlinx.serialization.json.JsonNull
    return kotlinx.serialization.json.buildJsonObject {
        put("id", kotlinx.serialization.json.JsonPrimitive(treatment.id))
        put("type", kotlinx.serialization.json.JsonPrimitive(treatment.type.stored))
        put("treated_at", day(treatment.date))
        put("product_name", text(treatment.productName))
        put("dose", text(treatment.dose))
        put("batch_number", text(treatment.batchNumber))
        put("animal_ids", kotlinx.serialization.json.JsonArray(animalServerIds.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("group_id", text(treatment.groupId))
        put("reason", text(treatment.reason))
        put("health_issue_code", text(treatment.healthIssueCode))
        put("event_ids", kotlinx.serialization.json.JsonArray(treatment.eventIds.map { kotlinx.serialization.json.JsonPrimitive(it) }))
        put("administered_by", text(treatment.administeredBy))
        put("treated_until", day(treatment.treatedUntil))
        put("next_dose_date", day(treatment.nextDoseDate))
        put("reminder_days_before", treatment.reminderDaysBefore?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
        put("milk_withdrawal_until", day(treatment.milkWithdrawalUntil))
        put("meat_withdrawal_until", day(treatment.meatWithdrawalUntil))
        put("cost", treatment.cost?.let { kotlinx.serialization.json.JsonPrimitive(it) } ?: kotlinx.serialization.json.JsonNull)
        put("notes", text(treatment.notes))
        //the place is sent only when it was written: a database that does not have the column yet (the script was not run) refuses any row that names it
        treatment.location?.let { put("location", kotlinx.serialization.json.JsonPrimitive(it)) }
    }
}

/**
 * the row of the table events for an event that is sent to the server: the same fields that [toEvent] reads, with the dates as timestamptz
 * texts and the data of the kind as a json object. [animalServerId] is the id of the animal on the server (the animal may have had an id that
 * only the phone knew when the event was made). the writer is not in it: the database fills recorded_by with the user that sends it
 */
fun eventUpsertRow(event: Event, animalServerId: Int): kotlinx.serialization.json.JsonObject {
    val json = EventJson.toJson(event)
    val row = kotlinx.serialization.json.buildJsonObject {
        put("id", kotlinx.serialization.json.JsonPrimitive(event.id))
        put("animal_id", kotlinx.serialization.json.JsonPrimitive(animalServerId))
        put("type", kotlinx.serialization.json.JsonPrimitive(EventJson.typeOf(event)))
        put("status", kotlinx.serialization.json.JsonPrimitive(event.status.stored))
        put("opened_at", kotlinx.serialization.json.JsonPrimitive(com.israel.cowboyfriend.offline.LocalSummary.isoOf(event.openedAt)))
        put("closed_at", event.closedAt?.let { kotlinx.serialization.json.JsonPrimitive(com.israel.cowboyfriend.offline.LocalSummary.isoOf(it)) }
            ?: kotlinx.serialization.json.JsonNull)
        put("description", kotlinx.serialization.json.JsonPrimitive(event.description))
        put("latitude", kotlinx.serialization.json.JsonPrimitive(event.latitude))
        put("longitude", kotlinx.serialization.json.JsonPrimitive(event.longitude))
        put("data", kotlinx.serialization.json.Json.parseToJsonElement(json.getJSONObject("data").toString()))
    }
    return row
}
