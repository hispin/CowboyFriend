package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import org.json.JSONArray
import org.json.JSONObject

/**
 * A treatment as a json text: this is how the treatments of the ranch are kept on the phone (one list, see [LocalDb], because a treatment
 * belongs to all the animals that got it and not to one of them). the names of the fields are the ones of the table treatments in
 * supabase/events.sql. the dates are milliseconds
 */
object TreatmentJson {

    fun toJson(treatment: Treatment): JSONObject = JSONObject().apply {
        put("id", treatment.id ?: JSONObject.NULL)
        put("type", treatment.type.stored)
        put("treated_at", treatment.date)
        put("product_name", treatment.productName ?: JSONObject.NULL)
        put("dose", treatment.dose ?: JSONObject.NULL)
        put("batch_number", treatment.batchNumber ?: JSONObject.NULL)
        put("animal_ids", JSONArray(treatment.animalIds))
        put("group_id", treatment.groupId ?: JSONObject.NULL)
        put("reason", treatment.reason ?: JSONObject.NULL)
        put("health_issue_code", treatment.healthIssueCode ?: JSONObject.NULL)
        put("event_ids", JSONArray(treatment.eventIds))
        put("administered_by", treatment.administeredBy ?: JSONObject.NULL)
        put("treated_until", treatment.treatedUntil ?: JSONObject.NULL)
        put("next_dose_date", treatment.nextDoseDate ?: JSONObject.NULL)
        put("reminder_days_before", treatment.reminderDaysBefore ?: JSONObject.NULL)
        put("milk_withdrawal_until", treatment.milkWithdrawalUntil ?: JSONObject.NULL)
        put("meat_withdrawal_until", treatment.meatWithdrawalUntil ?: JSONObject.NULL)
        put("cost", treatment.cost ?: JSONObject.NULL)
        put("notes", treatment.notes ?: JSONObject.NULL)
        put("location", treatment.location ?: JSONObject.NULL)
        put("recorded_by", treatment.recordedBy ?: JSONObject.NULL)
        put("recorded_at", treatment.recordedAt ?: JSONObject.NULL)
    }

    fun fromJson(json: JSONObject): Treatment {
        val animals = json.optJSONArray("animal_ids")
        val events = json.optJSONArray("event_ids")
        return Treatment(
            id = json.stringOrNull("id"),
            type = TreatmentType.fromStored(json.stringOrNull("type")),
            date = json.optLong("treated_at", 0L),
            productName = json.stringOrNull("product_name"),
            dose = json.stringOrNull("dose"),
            batchNumber = json.stringOrNull("batch_number"),
            animalIds = if (animals == null) emptyList() else (0 until animals.length()).map { animals.getInt(it) },
            groupId = json.stringOrNull("group_id"),
            reason = json.stringOrNull("reason"),
            healthIssueCode = json.stringOrNull("health_issue_code"),
            eventIds = if (events == null) emptyList() else (0 until events.length()).map { events.getString(it) },
            administeredBy = json.stringOrNull("administered_by"),
            treatedUntil = json.longOrNull("treated_until"),
            nextDoseDate = json.longOrNull("next_dose_date"),
            reminderDaysBefore = json.intOrNull("reminder_days_before"),
            milkWithdrawalUntil = json.longOrNull("milk_withdrawal_until"),
            meatWithdrawalUntil = json.longOrNull("meat_withdrawal_until"),
            cost = json.doubleOrNull("cost"),
            notes = json.stringOrNull("notes"),
            location = json.stringOrNull("location"),
            recordedBy = json.stringOrNull("recorded_by"),
            recordedAt = json.longOrNull("recorded_at")
        )
    }

    //the whole list of the treatments as one text, and back (an empty or unreadable text is an empty list)
    fun listToText(treatments: List<Treatment>): String = JSONArray(treatments.map { toJson(it) }).toString()

    fun listFromText(text: String?): List<Treatment> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(text)
            (0 until array.length()).map { fromJson(array.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}
