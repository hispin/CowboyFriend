package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.classes.CowGroup
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/** sends the groups that wait in the outbox (a part of [SyncEngine], in a file of its own): a group is written as a whole with the id made on the phone */
object GroupSync {

    const val TABLE = "cow_groups"
    const val OP_SAVE = "group_save"

    //every column is written, also an empty one (an area that was taken off a group is cleared in the table)
    val json = Json { encodeDefaults = true; ignoreUnknownKeys = true }

    /** sends [op] when it is a change of a group; false when it is a change of another kind */
    suspend fun send(client: SupabaseClient, op: LocalDb.Op): Boolean {
        if (op.type != OP_SAVE) return false
        val group = json.decodeFromString(CowGroup.serializer(), op.payload.getString("group"))
        var row = json.encodeToJsonElement(CowGroup.serializer(), group) as JsonObject
        //the day it was made is not erased by a phone that does not know it
        if (group.createdAt == null) row = JsonObject(row - "created_at")
        client.from(TABLE).upsert(row) {
            onConflict = "id"
            defaultToNull = false
        }
        return true
    }
}
