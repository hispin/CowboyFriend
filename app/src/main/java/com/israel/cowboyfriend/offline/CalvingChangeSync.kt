package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.CalvingIdDto
import com.israel.cowboyfriend.classes.Calving
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.json.JSONObject

/**
 * A calving that is saved already and is fixed or deleted (sent through [CalvingDetailsSync]). a calving that the phone made and that was not read from the
 * server yet has no id: it is found by its mother, its day and its outcome, after the changes that make it
 */
object CalvingChangeSync {

    const val OP_EDIT = "calving_edit"
    const val OP_DELETE = "calving_delete"

    /** queues the [fields] (columns of the table calvings) of [calving], as it was before the change; [newAt] is its day after it */
    fun queueEdit(db: LocalDb, cowId: Int, calving: Calving, newAt: Long, fields: JSONObject) {
        db.enqueue(OP_EDIT, key(cowId, calving).put("newAt", newAt).put("fields", fields))
    }

    /** queues the removal of [calving]. what still waits to be written on it is not sent any more */
    fun queueDelete(db: LocalDb, cowId: Int, calving: Calving) {
        val key = key(cowId, calving)
        //from the last change back: a change of the day that is not sent means that the server still has the day before it
        for (op in db.ops(withFailed = true).sortedByDescending { it.seq }) {
            val p = op.payload
            if ((op.type != OP_EDIT && op.type != CalvingDetailsSync.OP_SAVE) || p.optInt("cowId") != cowId || p.optString("outcome") != calving.outcome.stored) continue
            if (p.optLong("newAt", p.optLong("calvedAt")) != key.getLong("calvedAt")) continue
            key.put("calvedAt", p.getLong("calvedAt"))
            db.deleteOp(op.seq)
        }
        db.enqueue(OP_DELETE, key)
    }

    private fun key(cowId: Int, calving: Calving) = JSONObject().put("cowId", cowId).put("calvingId", calving.id ?: JSONObject.NULL)
        .put("calvedAt", calving.calvedAt).put("outcome", calving.outcome.stored)

    /** sends [op] when it is such a change; false when it is a change of another kind */
    suspend fun send(client: SupabaseClient, db: LocalDb, op: LocalDb.Op): Boolean {
        if (op.type != OP_EDIT && op.type != OP_DELETE) return false
        val p = op.payload
        val id = p.stringOrNull("calvingId") ?: run {
            val motherId = db.resolveId(p.getInt("cowId")) ?: error("the mother was not sent yet")
            CalvingDetailsSync.find(client, motherId, p.getLong("calvedAt"), p.getString("outcome"))
        }
        if (op.type == OP_EDIT) edit(client, id ?: error("the calving was not found"), p.getJSONObject("fields"))
        //a calving that never reached the server (its lambs were deleted before they were sent) has nothing to delete
        else if (id != null) delete(client, id)
        return true
    }

    //no row comes back when the server refused the change, and then it gives up so the user sees it
    private suspend fun edit(client: SupabaseClient, id: String, fields: JSONObject) {
        val changed = client.from("calvings").update(Json.parseToJsonElement(fields.toString()).jsonObject) {
            select(Columns.list("id"))
            filter { eq("id", id) }
        }.decodeList<CalvingIdDto>()
        check(changed.isNotEmpty()) { "the server did not change the calving" }
    }

    //only an owner or a coordinator may delete. its links to the calves go with it by the foreign keys, the calves stay
    private suspend fun delete(client: SupabaseClient, id: String) {
        client.from("calvings").delete { filter { eq("id", id) } }
        val stillThere = client.from("calvings").select(Columns.list("id")) { filter { eq("id", id) } }.decodeList<CalvingIdDto>().isNotEmpty()
        check(!stillThere) { "the server did not delete the calving" }
    }
}
