package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Origin
import com.israel.cowboyfriend.classes.PurchaseInfo
import org.json.JSONArray
import org.json.JSONObject

/**
 * A cow as a json text: this is how the cows are kept on the phone (see [LocalDb]) and how a new cow waits in the list of the
 * changes to send. only the data of the cow is written, the name of the mother (Cow.momLabel) is worked out again when
 * the list is loaded
 */
object CowJson {

    fun toJson(cow: Cow): JSONObject = JSONObject().apply {
        put("id", cow.id ?: JSONObject.NULL)
        put("number", cow.number ?: JSONObject.NULL)
        put("number_mom", cow.number_mom ?: JSONObject.NULL)
        put("gender", cow.gender ?: JSONObject.NULL)
        put("image_url", cow.image_url ?: JSONObject.NULL)
        put("user_id", cow.user_id ?: JSONObject.NULL)
        put("comment", cow.comment ?: JSONObject.NULL)
        put("latitude", cow.latitude ?: JSONObject.NULL)
        put("longitude", cow.longitude ?: JSONObject.NULL)
        put("location_updated_at", cow.location_updated_at ?: JSONObject.NULL)
        put("last_seen_at", cow.last_seen_at ?: JSONObject.NULL)
        put("cow_type", cow.cowType ?: JSONObject.NULL)
        //the fields of a calf and of a mother are written for every animal (empty for the others), so the format of the json did
        //not change when they moved to their classes (the changes that wait in the outbox were written in this format)
        val calf = cow as? Calf
        val mom = cow as? Mom
        put("with_mom", calf?.with_mom ?: JSONObject.NULL)
        put("weaned_at", cow.weanedAt ?: JSONObject.NULL)
        put("weaned_for", cow.weanedFor ?: JSONObject.NULL)
        put("candidate", cow.candidate ?: JSONObject.NULL)
        put("marked_tag", cow.isMarkedTag ?: JSONObject.NULL)
        put("corpse", cow.isCorpse)
        put("num_of_calvings", mom?.num_of_calvings ?: JSONObject.NULL)
        put("created_at", cow.created_at ?: JSONObject.NULL)
        //the column health_issues as it is (a copy that is kept in step with the events, see Cow.healthIssues)
        put("health_issues", JSONArray(cow.mirroredHealthIssues))
        put("mom_id", cow.momId ?: JSONObject.NULL)
        //the grazing area of the animal
        put("pasture_id", cow.pastureId ?: JSONObject.NULL)
        put("calving_difficulty", calf?.calvingDifficulty ?: CalvingDifficulty.NONE)
        put("last_calving_at", mom?.lastCalvingAt ?: JSONObject.NULL)
        put("last_calving_difficulty", mom?.lastCalvingDifficulty ?: JSONObject.NULL)
        put("hard_calvings", mom?.hardCalvings ?: 0)
        //the list of the calvings of a mother is kept on the phone too, so it is there when the phone has no network
        put("calvings", JSONArray((mom?.calvings ?: emptyList()).map { calvingToJson(it) }))
        put("calvings_before_arrival", mom?.calvingsBeforeArrival ?: JSONObject.NULL)
        //the fields of an existing or a bought animal (no columns in the table yet: they stay on the phone)
        put("origin", cow.origin?.stored ?: JSONObject.NULL)
        put("birth_date_estimated", cow.birthDateEstimated)
        put("purchase", cow.purchase?.let { purchase ->
            JSONObject().apply {
                put("seller", purchase.seller ?: JSONObject.NULL)
                put("purchase_date", purchase.purchaseDate ?: JSONObject.NULL)
                put("price", purchase.price ?: JSONObject.NULL)
            }
        } ?: JSONObject.NULL)
        put("electronic_tag", cow.electronicTag ?: JSONObject.NULL)
        put("breed", cow.breed ?: JSONObject.NULL)
        put("group_id", cow.groupId ?: JSONObject.NULL)
        //an animal that left the herd (it is not in the list, but a change that waits in the outbox may still hold it)
        put("left_at", cow.leftHerdAt ?: JSONObject.NULL)
        put("left_reason", cow.leftHerdReason ?: JSONObject.NULL)
        //the events of the animal are kept on the phone too, so they are there when the phone has no network
        put("events", JSONArray(cow.events.map { EventJson.toJson(it) }))
        //the weighings are kept on the phone too, like the events
        put("weighings", JSONArray(cow.weighings.map { WeighingJson.toJson(it) }))
        put("pending_sync", cow.pendingSync)
        put("created_locally_at", cow.createdLocallyAt ?: JSONObject.NULL)
        put("prev_seen_known", cow.prevSeenKnown)
        put("prev_seen_at", cow.prevSeenAt ?: JSONObject.NULL)
    }

    /**
     * the fields of the edit window that are sent only when they are not what was [saved]: a number that was fixed, and the breed (so a server that does not have
     * the column of the breed never gets it from an app that has no breeds)
     */
    fun putChanged(fields: JSONObject, cow: Cow, saved: Cow?) {
        if (cow.number != null && cow.number != saved?.number) fields.put("number", cow.number)
        if (cow.breed != saved?.breed) fields.put("breed", cow.breed ?: JSONObject.NULL)
    }

    fun fromJson(json: JSONObject): Cow {
        val cow = Cow.create(
            number = json.intOrNull("number"),
            number_mom = json.intOrNull("number_mom"),
            gender = json.stringOrNull("gender"),
            image_url = json.stringOrNull("image_url"),
            user_id = json.stringOrNull("user_id"),
            comment = json.stringOrNull("comment"),
            latitude = json.doubleOrNull("latitude"),
            longitude = json.doubleOrNull("longitude"),
            location_updated_at = json.longOrNull("location_updated_at"),
            last_seen_at = json.longOrNull("last_seen_at"),
            cowType = json.stringOrNull("cow_type"),
            with_mom = json.longOrNull("with_mom"),
            isMarkedTag = if (json.isNull("marked_tag")) null else json.optBoolean("marked_tag")
        )
        cow.id = json.intOrNull("id")
        cow.isCorpse = json.optBoolean("corpse", false)
        cow.created_at = json.longOrNull("created_at")
        val health = json.optJSONArray("health_issues")
        cow.mirroredHealthIssues = if (health == null) emptyList() else (0 until health.length()).map { health.getString(it) }
        cow.momId = json.intOrNull("mom_id")
        cow.pastureId = json.stringOrNull("pasture_id")
        //the fields of the own class (a calf: the difficulty of its birth; a mother: the calvings)
        if (cow is Calf) {
            cow.calvingDifficulty = json.optInt("calving_difficulty", 0)
        }
        cow.weanedAt = json.longOrNull("weaned_at")
        cow.weanedFor = json.stringOrNull("weaned_for")
        cow.candidate = if (json.isNull("candidate")) null else json.optBoolean("candidate")
        if (cow is Mom) {
            cow.num_of_calvings = json.intOrNull("num_of_calvings")
            cow.lastCalvingAt = json.longOrNull("last_calving_at")
            cow.lastCalvingDifficulty = json.intOrNull("last_calving_difficulty")
            cow.hardCalvings = json.optInt("hard_calvings", 0)
            //a cow saved before the list existed has no "calvings": an empty list
            val calvings = json.optJSONArray("calvings")
            cow.calvings = if (calvings == null) emptyList() else (0 until calvings.length()).map { calvingFromJson(calvings.getJSONObject(it)) }
            cow.calvingsBeforeArrival = json.intOrNull("calvings_before_arrival")
        }
        //the fields of an existing or a bought animal; a cow saved before them has none
        cow.origin = Origin.fromStored(json.stringOrNull("origin"))
        cow.birthDateEstimated = json.optBoolean("birth_date_estimated", false)
        json.optJSONObject("purchase")?.let { purchase ->
            cow.purchase = PurchaseInfo(
                seller = purchase.stringOrNull("seller"),
                purchaseDate = purchase.longOrNull("purchase_date"),
                price = purchase.doubleOrNull("price")
            )
        }
        cow.electronicTag = json.stringOrNull("electronic_tag")
        cow.breed = json.stringOrNull("breed")
        cow.groupId = json.stringOrNull("group_id")
        cow.leftHerdAt = json.longOrNull("left_at")
        cow.leftHerdReason = json.stringOrNull("left_reason")
        //a cow saved before the events existed has none; an event of a kind that this version does not know is skipped
        val events = json.optJSONArray("events")
        cow.events = if (events == null) emptyList() else (0 until events.length()).mapNotNull { EventJson.fromJson(events.getJSONObject(it)) }
        //a cow saved before the weighings existed has none
        val weighings = json.optJSONArray("weighings")
        cow.weighings = if (weighings == null) emptyList() else (0 until weighings.length()).mapNotNull { WeighingJson.fromJson(weighings.getJSONObject(it)) }
        cow.pendingSync = json.optBoolean("pending_sync", false)
        cow.createdLocallyAt = json.longOrNull("created_locally_at")
        cow.prevSeenKnown = json.optBoolean("prev_seen_known", false)
        cow.prevSeenAt = json.longOrNull("prev_seen_at")
        return cow
    }
}

//one calving of the list of a mother as json, and back
private fun calvingToJson(calving: Calving): JSONObject = JSONObject().apply {
    put("id", calving.id ?: JSONObject.NULL)
    put("mother_id", calving.motherId ?: JSONObject.NULL)
    put("calved_at", calving.calvedAt)
    put("sire_id", calving.sireId ?: JSONObject.NULL)
    put("litter_size", calving.litterSize)
    put("difficulty", calving.difficulty)
    put("outcome", calving.outcome.stored)
    put("calf_ids", JSONArray(calving.calfIds))
    put("latitude", calving.latitude ?: JSONObject.NULL)
    put("longitude", calving.longitude ?: JSONObject.NULL)
    put("notes", calving.notes ?: JSONObject.NULL)
    put("milk_score", calving.milkScore ?: JSONObject.NULL)
    put("recorded_by", calving.recordedBy ?: JSONObject.NULL)
    put("recorded_at", calving.recordedAt ?: JSONObject.NULL)
}

private fun calvingFromJson(json: JSONObject): Calving {
    val calves = json.optJSONArray("calf_ids")
    return Calving(
        id = json.stringOrNull("id"),
        motherId = json.intOrNull("mother_id"),
        calvedAt = json.optLong("calved_at", 0L),
        sireId = json.intOrNull("sire_id"),
        litterSize = json.optInt("litter_size", 1),
        difficulty = json.optInt("difficulty", 0),
        outcome = CalvingOutcome.fromStored(json.stringOrNull("outcome")),
        calfIds = if (calves == null) emptyList() else (0 until calves.length()).map { calves.getInt(it) },
        latitude = json.doubleOrNull("latitude"),
        longitude = json.doubleOrNull("longitude"),
        notes = json.stringOrNull("notes"),
        milkScore = json.intOrNull("milk_score"),
        recordedBy = json.stringOrNull("recorded_by"),
        recordedAt = json.longOrNull("recorded_at")
    )
}

//the readers of a json object that give null for a missing or null value (org.json gives 0 / "null" instead)
fun JSONObject.intOrNull(key: String): Int? = if (isNull(key)) null else optInt(key)
fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else optLong(key)
fun JSONObject.doubleOrNull(key: String): Double? = if (isNull(key)) null else optDouble(key)
fun JSONObject.stringOrNull(key: String): String? = if (isNull(key)) null else optString(key)
