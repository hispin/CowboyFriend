package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.WeighingRowDto
import com.israel.cowboyfriend.DB.WeighingUpsertDto
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns

/**
 * sends the weighings that wait in the outbox (it is a part of [SyncEngine], in a file of its own): a weighing that was saved is written as a whole
 * with the id that was made on the phone, so a second try writes the same row; a weighing that was deleted on the phone is deleted from the table
 */
object WeighingSync {

    const val TABLE = "weighings"
    const val OP_SAVE = "weighing_save"
    const val OP_DELETE = "weighing_delete"

    /** sends [op] when it is a change of a weighing; false when it is a change of another kind */
    suspend fun send(client: SupabaseClient, db: LocalDb, op: LocalDb.Op): Boolean {
        when (op.type) {
            OP_SAVE -> save(client, db, op)
            OP_DELETE -> delete(client, op)
            else -> return false
        }
        return true
    }

    //the animal may be a cow that was made on the phone: its id is the one of the server by now (the changes are sent in the order they were made)
    private suspend fun save(client: SupabaseClient, db: LocalDb, op: LocalDb.Op) {
        val weighing = WeighingJson.fromJson(op.payload.getJSONObject("weighing")) ?: error("a weighing without a weight")
        val animalId = weighing.animalId?.let { db.resolveId(it) } ?: error("the animal was not sent yet")
        val row = WeighingUpsertDto(
            id = weighing.id ?: error("a weighing without an id"), animal_id = animalId,
            weighed_at = LocalSummary.isoOf(weighing.weighedAt), weight_kg = weighing.weightKg, kind = weighing.kind.stored
        )
        client.from(TABLE).upsert(row) {
            onConflict = "id"
            defaultToNull = false
        }
    }

    //a row that is already gone is fine, and so is a table that does not exist (there is nothing to delete). a row that is still there after the delete
    //means the server refused (the weighing of another user), and then the change gives up so the user sees it
    private suspend fun delete(client: SupabaseClient, op: LocalDb.Op) {
        val id = op.payload.getString("weighingId")
        try {
            client.from(TABLE).delete { filter { eq("id", id) } }
            val stillThere = client.from(TABLE).select(Columns.list("id", "animal_id", "weight_kg")) {
                filter { eq("id", id) }
            }.decodeList<WeighingRowDto>().isNotEmpty()
            check(!stillThere) { "the server did not delete the weighing" }
        } catch (e: RestException) {
            if (e.statusCode != 404 && e.message?.contains("PGRST205") != true) throw e
        }
    }
}
