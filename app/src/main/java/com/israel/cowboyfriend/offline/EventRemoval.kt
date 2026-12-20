package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.EventRowDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import org.json.JSONObject

/** An event that is deleted (a part of [SyncEngine], in a file of its own, like [TreatmentRemoval]): its links to treatments go with it by the foreign keys */
object EventRemoval {

    const val OP_DELETE = "event_delete"

    /** queues the removal of the event [id] of the animal [cowId] from the table */
    fun queue(db: LocalDb, cowId: Int, id: String) {
        dropWaiting(db, id)
        db.enqueue(OP_DELETE, JSONObject().put("cowId", cowId).put("eventId", id))
    }

    /** a save of the event [id] that still waits (or gave up) is not sent any more: a newer change of the same event takes its place */
    fun dropWaiting(db: LocalDb, id: String) = db.ops(withFailed = true)
        .filter { it.type == SyncEngine.OP_EVENT_SAVE && it.payload.optJSONObject("event")?.optString("id") == id }
        .forEach { db.deleteOp(it.seq) }

    /**
     * sends [op] when it is the removal of an event; false when it is a change of another kind. a row that is already gone is fine; a row that is still there
     * means the server refused (only an owner or a coordinator may delete), and then the change gives up so the user sees it
     */
    suspend fun send(client: SupabaseClient, op: LocalDb.Op): Boolean {
        if (op.type != OP_DELETE) return false
        val id = op.payload.getString("eventId")
        client.from("events").delete { filter { eq("id", id) } }
        val stillThere = client.from("events").select(Columns.list("id", "animal_id", "type")) { filter { eq("id", id) } }.decodeList<EventRowDto>().isNotEmpty()
        check(!stillThere) { "the server did not delete the event" }
        return true
    }
}
