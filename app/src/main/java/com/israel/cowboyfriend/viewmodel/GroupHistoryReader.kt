package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.classes.GroupLogKind
import com.israel.cowboyfriend.classes.GroupLogRow
import com.israel.cowboyfriend.global.parseTimestampMillis
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.allRows
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.query.Order
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** a row of the table group_log as it is read */
@Serializable
data class GroupLogDto(
    val kind: String? = null,
    @SerialName("group_id") val groupId: String? = null,
    @SerialName("animal_id") val animalId: Int? = null,
    @SerialName("from_group") val fromGroup: String? = null,
    @SerialName("from_pasture") val fromPasture: String? = null,
    @SerialName("to_pasture") val toPasture: String? = null,
    @SerialName("happened_at") val happenedAt: String? = null,
    @SerialName("recorded_by") val recordedBy: String? = null
) {
    //the line, or null for a kind that this version does not know or a line without a time
    fun toRow(): GroupLogRow? {
        val known = GroupLogKind.fromStored(kind) ?: return null
        val at = parseTimestampMillis(happenedAt) ?: return null
        return GroupLogRow(known, at, groupId, fromGroup, animalId, fromPasture, toPasture, recordedBy)
    }
}

/** the number and the birth day of an animal (for one that left the herd and is not in the list any more) */
@Serializable
data class AnimalNumberDto(val id: Int, val number: Int? = null, @SerialName("created_at") val createdAt: String? = null)

/**
 * reads the history of the groups from the server (the table group_log, written by the database itself, see supabase/groups.sql). the last read is kept
 * on the phone, so it is shown also without a network
 */
object GroupHistoryReader {

    private const val KEY = "group_log"
    //how many of the latest lines are read (a move of many animals is a line for each of them)
    private const val LINES = 1000L

    private val json = Json { ignoreUnknownKeys = true }

    /** the lines of the last read that succeeded, empty when there was none */
    fun cached(): List<GroupLogRow> = OfflineHub.db.kvGet(KEY)?.let { text ->
        runCatching { json.decodeFromString(ListSerializer(GroupLogDto.serializer()), text) }.getOrNull()
    }.orEmpty().mapNotNull { it.toRow() }

    /** reads the latest lines and keeps them; throws without a login, a network or the table */
    suspend fun read(): List<GroupLogRow> {
        if (!SupabaseProvider.awaitLogin()) error("no login")
        val lines = SupabaseProvider.get().from("group_log").select {
            order("happened_at", Order.DESCENDING)
            limit(LINES)
        }.decodeList<GroupLogDto>()
        OfflineHub.db.kvSet(KEY, json.encodeToString(ListSerializer(GroupLogDto.serializer()), lines))
        return lines.mapNotNull { it.toRow() }
    }

    /** the numbers of the animals with these ids, for the ones that are not in the list of the phone */
    suspend fun numbersOf(ids: List<Int>): List<AnimalNumberDto> =
        SupabaseProvider.get().allRows<AnimalNumberDto>("CowDetails", Columns.list("id", "number", "created_at")) { isIn("id", ids) }
}
