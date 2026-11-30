package com.israel.cowboyfriend.offline

import com.israel.cowboyfriend.DB.RanchNameDto
import com.israel.cowboyfriend.DB.UsersInfoDto
import com.israel.cowboyfriend.DB.UsersInfoMapElementsDto
import com.israel.cowboyfriend.classes.MapChange
import com.israel.cowboyfriend.classes.MapElement
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject

/**
 * The name of the farm and the items of its map (gates, pens, bones). an owner and a coordinator share the ones of the farm (the columns name and
 * map_element of the table ranches, supabase/farm_access.sql). everyone else, and a server where the script was not run yet, keeps them by the e-mail
 * of the user (the table UsersInfo), as before
 */
object FarmData {

    private const val RANCHES = "ranches"
    private const val USERS = "UsersInfo"
    private const val ELEMENTS = "map_element"
    //the keys of the change in the payload of the waiting save of the items
    private const val CHANGED = "changed"
    private const val REMOVED = "removed"
    //the codes of the server for a column that does not exist: the script farm_access.sql was not run yet
    private val NO_COLUMN = setOf("42703", "PGRST204")

    /** the name of the farm of [email], null when there is none. throws without a network */
    suspend fun name(client: SupabaseClient, db: LocalDb, email: String): String? {
        val access = FarmScope.refresh(client, db, email)
        if (access?.seesWholeHerd == true) {
            val farm = client.from(RANCHES).select(Columns.list("name", "legacy_email")) { filter { eq("id", access.ranchId) } }
                .decodeList<RanchNameDto>().firstOrNull()
            //a farm that was made of an old user without a farm name has the e-mail as its name: that is not a name to show
            val name = farm?.name?.takeIf { it.isNotBlank() && !it.equals(farm.legacy_email, ignoreCase = true) }
            if (name != null) return name
        }
        return client.from(USERS).select { filter { eq("email", email) } }
            .decodeList<UsersInfoDto>().firstOrNull()?.name?.takeIf { it.isNotBlank() }
    }

    /** the items of the map that [email] sees: the ones of the farm, or his own (see the class) */
    suspend fun mapElements(client: SupabaseClient, db: LocalDb, email: String): List<MapElement> =
        sharedFarm(client, db, email)?.let { farmElements(client, it) } ?: userElements(client, email)

    /** writes the change of the items that waits in the outbox ([payload]: email, elements, merge and the change, see MapRepository) */
    suspend fun saveMapElements(client: SupabaseClient, db: LocalDb, payload: JSONObject) {
        val email = payload.getString("email")
        val phone = Json.decodeFromString<List<MapElement>>(payload.getString("elements"))
        val farm = sharedFarm(client, db, email)
        val onFarm = farm?.let { farmElements(client, it) }
        if (farm != null && onFarm != null) {
            //other users of the farm change the same list: only what was changed on this phone is written into it
            write(client, RANCHES, "id", farm, changeOf(payload).applyTo(onFarm, phone))
        } else {
            //the list of the user is written as a whole; when it was never read on this phone, the items that the server holds are kept
            var elements = phone
            if (payload.optBoolean("merge", false)) {
                elements = elements + userElements(client, email).filter { server -> elements.none { it.id == server.id } }
            }
            write(client, USERS, "email", email, elements)
        }
    }

    //puts the change into the payload of the waiting save
    fun putChange(payload: JSONObject, change: MapChange) {
        payload.put(CHANGED, JSONArray(change.changed.toList())).put(REMOVED, JSONArray(change.removed.toList()))
    }

    /** the change of a waiting save. a save of an older version has none: all its items count as changed (they are added, nothing is removed) */
    fun changeOf(payload: JSONObject): MapChange {
        fun ids(key: String): Set<String>? = payload.optJSONArray(key)?.let { list -> (0 until list.length()).map { list.getString(it) }.toSet() }
        val changed = ids(CHANGED)
            ?: Json.decodeFromString<List<MapElement>>(payload.getString("elements")).map { it.id }.toSet()
        return MapChange(changed, ids(REMOVED).orEmpty())
    }

    //the farm whose items the user shares, null when he keeps his own
    private suspend fun sharedFarm(client: SupabaseClient, db: LocalDb, email: String): String? {
        val access = FarmScope.saved(db) ?: FarmScope.refresh(client, db, email)
        return access?.takeIf { it.seesWholeHerd }?.ranchId
    }

    //the items of the farm; null when the table does not have the column yet
    private suspend fun farmElements(client: SupabaseClient, farm: String): List<MapElement>? = try {
        client.from(RANCHES).select(Columns.list(ELEMENTS)) { filter { eq("id", farm) } }
            .decodeList<UsersInfoMapElementsDto>().firstOrNull()?.mapElement.orEmpty()
    } catch (e: PostgrestRestException) {
        if (e.code !in NO_COLUMN) throw e
        null
    }

    private suspend fun userElements(client: SupabaseClient, email: String): List<MapElement> =
        client.from(USERS).select(Columns.list(ELEMENTS)) { filter { eq("email", email) } }
            .decodeList<UsersInfoMapElementsDto>().firstOrNull()?.mapElement.orEmpty()

    //writes the whole list into one row; no row means the server did not take it (no such row, or no permission)
    private suspend fun write(client: SupabaseClient, table: String, key: String, value: String, elements: List<MapElement>) {
        val rows = client.from(table).update({ set(ELEMENTS, elements) }) {
            filter { eq(key, value) }
            select(Columns.list(ELEMENTS))
        }.decodeList<UsersInfoMapElementsDto>()
        check(rows.isNotEmpty()) { "no row was updated" }
    }
}
