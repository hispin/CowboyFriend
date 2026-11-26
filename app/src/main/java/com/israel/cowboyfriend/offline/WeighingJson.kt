package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import org.json.JSONObject

/** a weighing as a json text: this is how it is kept on the phone (inside its cow, see [CowJson]) and how it waits to be sent */
object WeighingJson {

    fun toJson(weighing: Weighing): JSONObject = JSONObject().apply {
        put("id", weighing.id ?: JSONObject.NULL)
        put("animal_id", weighing.animalId ?: JSONObject.NULL)
        put("weighed_at", weighing.weighedAt)
        put("weight_kg", weighing.weightKg)
        put("kind", weighing.kind.stored)
        put("recorded_by", weighing.recordedBy ?: JSONObject.NULL)
        put("recorded_at", weighing.recordedAt ?: JSONObject.NULL)
    }

    //null for a record without a weight (nothing to show)
    fun fromJson(json: JSONObject): Weighing? {
        val kg = json.doubleOrNull("weight_kg") ?: return null
        return Weighing(
            id = json.stringOrNull("id"),
            animalId = json.intOrNull("animal_id"),
            weighedAt = json.optLong("weighed_at", 0L),
            weightKg = kg,
            kind = WeighingKind.fromStored(json.stringOrNull("kind")),
            recordedBy = json.stringOrNull("recorded_by"),
            recordedAt = json.longOrNull("recorded_at")
        )
    }
}
