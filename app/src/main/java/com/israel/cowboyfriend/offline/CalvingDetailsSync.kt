package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.CalvingIdDto
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Mom
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import org.json.JSONObject

/**
 * The note of a calving, its place, and how many were born in a calving without a living one (a part of [SyncEngine], in a file of its own). the calving itself is
 * written together with its calves, so this change waits in the outbox after them: it finds the calving by its mother, its day and its outcome and
 * updates it. a second try writes the same values. an app that does not enter these fields never makes such a change
 */
object CalvingDetailsSync {

    const val OP_SAVE = "calving_details"

    //a calving without a calf is found by its exact time (the time is written to the thousandth of a second, a second of margin is enough)
    private const val EXACT_MILLIS = 1000L

    /**
     * puts the [notes], the [Calving.litterSize] and the [place] (latitude, longitude) of [calving] on the calving of [mother] on the phone and in the outbox; without
     * a place the one that it has stays. the caller publishes the list
     */
    fun save(db: LocalDb, mother: Mom, calving: Calving, litterSize: Int, notes: String?, place: Pair<Double, Double>? = null) {
        mother.calvings = mother.calvings.map {
            if (it !== calving) it
            else it.copy(litterSize = litterSize, notes = notes, latitude = place?.first ?: it.latitude, longitude = place?.second ?: it.longitude)
        }
        mother.pendingSync = true
        db.saveCow(mother)
        db.enqueue(
            OP_SAVE, JSONObject().put("cowId", mother.id).put("calvedAt", calving.calvedAt).put("outcome", calving.outcome.stored)
                .put("litterSize", litterSize).put("notes", notes ?: JSONObject.NULL)
                .put("latitude", place?.first ?: JSONObject.NULL).put("longitude", place?.second ?: JSONObject.NULL)
        )
    }

    /** sends [op] when it is such a change; false when it is a change of another kind */
    suspend fun send(client: SupabaseClient, db: LocalDb, op: LocalDb.Op): Boolean {
        //a calving that is fixed or deleted
        if (op.type != OP_SAVE) return CalvingChangeSync.send(client, db, op)
        val p = op.payload
        val motherId = db.resolveId(p.getInt("cowId")) ?: error("the mother was not sent yet")
        val id = find(client, motherId, p.getLong("calvedAt"), p.getString("outcome")) ?: error("the calving was not found")
        val notes = p.stringOrNull("notes")
        val latitude = p.doubleOrNull("latitude")
        val longitude = p.doubleOrNull("longitude")
        client.from("calvings").update({
            set("litter_size", p.getInt("litterSize"))
            set("notes", notes)
            if (latitude != null && longitude != null) {
                set("latitude", latitude)
                set("longitude", longitude)
            }
        }) { filter { eq("id", id) } }
        return true
    }

    /** the id on the server of the calving of [motherId] on [at] with this [outcome], or null */
    internal suspend fun find(client: SupabaseClient, motherId: Int, at: Long, outcome: String): String? {
        //a living calf may have joined a calving of the same day, so its calving is looked for in the same range (see SyncEngine.findCalvingOfTheDay)
        val margin = if (outcome == CalvingOutcome.ALIVE.stored) Calving.SAME_CALVING_MILLIS else EXACT_MILLIS
        return client.from("calvings").select(Columns.list("id")) {
            filter {
                eq("mother_id", motherId)
                eq("calf_outcome", outcome)
                gte("calved_at", LocalSummary.isoOf(at - margin))
                lte("calved_at", LocalSummary.isoOf(at + margin))
            }
        }.decodeList<CalvingIdDto>().firstOrNull()?.id
    }
}
