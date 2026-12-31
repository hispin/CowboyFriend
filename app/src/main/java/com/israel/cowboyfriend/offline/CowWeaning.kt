package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Cow
import org.json.JSONObject

/**
 * The sending of what a weaned young one is for (the column weaned_for, supabase/weaned_for.sql): a change of its own in the outbox, like the group
 * ([CowGroupLink]). while it waits (also as failed: the script did not run yet) the choice of the phone wins over what the server holds
 */
object CowWeaning {

    private const val COLUMN = "weaned_for"

    /** a weaning (or its undo): the day goes into [fields] of the change, and the purpose waits as a change of its own */
    fun write(db: LocalDb, fields: JSONObject, cow: Cow) {
        fields.put("weaned_at", cow.weanedAt?.let { LocalSummary.isoOf(it) } ?: JSONObject.NULL)
        enqueue(db, cow)
    }

    //queues the purpose of [cow] when it changed (before the cow is saved on the phone); an older one that gave up is dropped
    private fun enqueue(db: LocalDb, cow: Cow) {
        val id = cow.id ?: return
        if (db.getCow(id)?.weanedFor == cow.weanedFor) return
        val own = db.resolveId(id) ?: id
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            if (op.failed && (db.resolveId(of) ?: of) == own) db.deleteOp(op.seq)
        }
        val fields = JSONObject().put(COLUMN, cow.weanedFor ?: JSONObject.NULL)
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
    }

    /** puts on the [cows] that were read from the server what was chosen on the phone and did not reach it */
    fun overlay(db: LocalDb, cows: List<Cow>) {
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            val id = db.resolveId(of) ?: of
            val fields = op.payload.getJSONObject("fields")
            cows.firstOrNull { it.id == id }?.weanedFor = if (fields.isNull(COLUMN)) null else fields.getString(COLUMN)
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
