package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Cow
import org.json.JSONObject

/**
 * The sending of the mark of a replacement heifer (the column candidate, supabase/candidate.sql): a change of its own in the outbox, like
 * [CowWeaning]. while it waits (also as failed: the script did not run yet) the choice of the phone wins over what the server holds
 */
object CowCandidate {

    private const val COLUMN = "candidate"

    /** queues the mark of [cow] when it changed (call it before the cow is saved on the phone); an older one that gave up is dropped */
    fun enqueue(db: LocalDb, cow: Cow) {
        val id = cow.id ?: return
        if (db.getCow(id)?.candidate == cow.candidate) return
        val own = db.resolveId(id) ?: id
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            if (op.failed && (db.resolveId(of) ?: of) == own) db.deleteOp(op.seq)
        }
        val fields = JSONObject().put(COLUMN, cow.candidate ?: JSONObject.NULL)
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
    }

    /** puts on the [cows] that were read from the server what was chosen on the phone and did not reach it */
    fun overlay(db: LocalDb, cows: List<Cow>) {
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            val id = db.resolveId(of) ?: of
            val fields = op.payload.getJSONObject("fields")
            cows.firstOrNull { it.id == id }?.candidate = if (fields.isNull(COLUMN)) null else fields.getBoolean(COLUMN)
        }
    }

    /** true when the server refused because the column does not exist yet (the message of PostgREST names it) */
    fun isMissingColumn(error: Throwable): Boolean = error.message?.contains("'$COLUMN' column") == true

    private fun cowOf(op: LocalDb.Op): Int? {
        if (op.type != SyncEngine.OP_COW_UPDATE) return null
        val fields = op.payload.optJSONObject("fields") ?: return null
        return if (fields.has(COLUMN)) op.payload.getInt("cowId") else null
    }
}
