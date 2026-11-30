package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.Treatment
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import org.json.JSONObject

/**
 * A treatment that is taken back (the undo of a treatment of a group): it leaves the phone at once, and the table when the change is sent (a part of
 * [SyncEngine], in a file of its own). its links to the animals go with it by the foreign keys of the server
 */
object TreatmentRemoval {

    const val OP_DELETE = "treatment_delete"

    /** takes the treatment [id] off the phone ([remaining] are the other treatments) and queues its removal from the table */
    fun queue(db: LocalDb, id: String, remaining: List<Treatment>) {
        db.kvSet("treatments", TreatmentJson.listToText(remaining))
        //a save of it that still waits (or gave up) is not sent any more. the removal is queued also then: the save may be on its way right now
        db.ops(withFailed = true)
            .filter { it.type == SyncEngine.OP_TREATMENT_SAVE && it.payload.optJSONObject("treatment")?.optString("id") == id }
            .forEach { db.deleteOp(it.seq) }
        db.enqueue(OP_DELETE, JSONObject().put("treatmentId", id))
    }

    /**
     * sends [op] when it is the removal of a treatment; false when it is a change of another kind. a row that is already gone is fine; a row that is still
     * there means the server refused (the treatment of another user), and then the change gives up so the user sees it
     */
    suspend fun send(client: SupabaseClient, op: LocalDb.Op): Boolean {
        if (op.type != OP_DELETE) return false
        val id = op.payload.getString("treatmentId")
        client.from("treatments").delete { filter { eq("id", id) } }
        val stillThere = client.from("treatments").select(Columns.list("id")) { filter { eq("id", id) } }.decodeList<TreatmentRowDto>().isNotEmpty()
        check(!stillThere) { "the server did not delete the treatment" }
        return true
    }
}
