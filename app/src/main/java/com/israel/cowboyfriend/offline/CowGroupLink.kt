package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Cow
import org.json.JSONObject

/**
 * The sending of the group of an animal (the columns group_id and group_since of CowDetails, supabase/groups.sql). like the grazing area ([CowPasture])
 * it is a change of its own in the outbox. the changes that wait are sent in their order (the server writes every move into the history), and while a
 * change waits (also as failed) the group that was chosen on the phone wins over what the server holds
 */
object CowGroupLink {

    private const val COLUMN = "group_id"
    private const val SINCE = "group_since"

    /** the group of [cow] (also "no group") waits to be sent; a change of this cow that gave up before is dropped, so it cannot come back over it */
    fun enqueue(db: LocalDb, cow: Cow, at: Long = System.currentTimeMillis()) {
        val id = cow.id ?: return
        val own = db.resolveId(id) ?: id
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            if (op.failed && (db.resolveId(of) ?: of) == own) db.deleteOp(op.seq)
        }
        val fields = JSONObject().put(COLUMN, cow.groupId ?: JSONObject.NULL).put(SINCE, LocalSummary.isoOf(at))
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
    }

    /** puts on the [cows] that were read from the server the groups that were chosen on the phone and did not reach it (in the order they were chosen) */
    fun overlay(db: LocalDb, cows: List<Cow>) {
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            val id = db.resolveId(of) ?: of
            val fields = op.payload.getJSONObject("fields")
            cows.firstOrNull { it.id == id }?.groupId = if (fields.isNull(COLUMN)) null else fields.getString(COLUMN)
        }
    }

    /** how many changes of the groups (of a group itself, or of the group of an animal) wait to be sent, also as failed */
    fun waiting(db: LocalDb): Int = db.ops(withFailed = true).count { it.type == GroupSync.OP_SAVE || cowOf(it) != null }

    /** true when the server refused because the columns do not exist yet (the message of PostgREST names them) */
    fun isMissingColumn(error: Throwable): Boolean =
        error.message?.let { it.contains("'$SINCE' column") || it.contains("'$COLUMN' column") } == true

    //the cow of a change of a group, or null when [op] is another change
    private fun cowOf(op: LocalDb.Op): Int? {
        if (op.type != SyncEngine.OP_COW_UPDATE) return null
        val fields = op.payload.optJSONObject("fields") ?: return null
        return if (fields.has(SINCE)) op.payload.getInt("cowId") else null
    }
}
