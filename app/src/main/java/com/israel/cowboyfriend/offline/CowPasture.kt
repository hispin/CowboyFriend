package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.Cow
import org.json.JSONObject

/**
 * The sending of the grazing area of an animal (the column pasture_id of CowDetails, supabase/cow_pasture.sql). it is a change of its own in the outbox and
 * not one of the fields of the edit window or of the new animal: a database that does not have the column yet refuses only this change, and the rest of
 * what the user saved is sent. while it waits (also as failed) the area that was chosen on the phone wins over what the server holds
 */
object CowPasture {

    const val COLUMN = "pasture_id"

    /** the area of [cow] (also "no area") waits to be sent; an older choice of the same cow that still waits is dropped, so it cannot come back later */
    fun enqueue(db: LocalDb, cow: Cow) {
        val id = cow.id ?: return
        val own = db.resolveId(id) ?: id
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            if ((db.resolveId(of) ?: of) == own) db.deleteOp(op.seq)
        }
        val fields = JSONObject().put(COLUMN, cow.pastureId ?: JSONObject.NULL)
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
    }

    /** puts on the [cows] that were read from the server the areas that were chosen on the phone and did not reach it (in the order they were chosen) */
    fun overlay(db: LocalDb, cows: List<Cow>) {
        for (op in db.ops(withFailed = true)) {
            val of = cowOf(op) ?: continue
            val id = db.resolveId(of) ?: of
            val fields = op.payload.getJSONObject("fields")
            cows.firstOrNull { it.id == id }?.pastureId = if (fields.isNull(COLUMN)) null else fields.getString(COLUMN)
        }
    }

    /** true when the server refused because the column does not exist yet (the message of PostgREST names it) */
    fun isMissingColumn(error: Throwable): Boolean = error.message?.contains("'$COLUMN' column") == true

    //the cow of a change of an area, or null when [op] is another change
    private fun cowOf(op: LocalDb.Op): Int? {
        if (op.type != SyncEngine.OP_COW_UPDATE) return null
        val fields = op.payload.optJSONObject("fields") ?: return null
        return if (fields.length() == 1 && fields.has(COLUMN)) op.payload.getInt("cowId") else null
    }
}
