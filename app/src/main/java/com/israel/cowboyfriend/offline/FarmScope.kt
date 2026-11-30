package com.israel.cowboyfriend.offline

import android.util.Log
import com.israel.cowboyfriend.DB.CowCalvingsDto
import com.israel.cowboyfriend.DB.FarmMemberDto
import com.israel.cowboyfriend.classes.FarmAccess
import com.israel.cowboyfriend.classes.FarmMember
import com.israel.cowboyfriend.global.parseTimestampMillis
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Columns
import io.github.jan.supabase.postgrest.result.PostgrestResult
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.json.JSONObject

/**
 * Which animals the app reads from the server, by the farm and the role of the user (see [FarmAccess]): the whole herd of the farm for an owner and a
 * coordinator, the animals that the user added for everyone else. the farm and the role are kept on the phone, so they are known without a network, in
 * the background sync too. they are removed with the rest of the data when another user signs in (LocalDb.wipe)
 */
object FarmScope {

    private const val TAG = "FarmScope"
    //the key of the table kv of the phone
    private const val KEY = "farm_access"
    private const val COWS = "CowDetails"

    //the farm and the role as they were read the last time (null: not known)
    fun saved(db: LocalDb): FarmAccess? = db.kvGet(KEY)?.let { text ->
        runCatching { JSONObject(text).let { FarmAccess(it.getString("ranch_id"), it.getString("role")) } }.getOrNull()
    }

    private fun save(db: LocalDb, access: FarmAccess?) =
        db.kvSet(KEY, access?.let { JSONObject().put("ranch_id", it.ranchId).put("role", it.role).toString() })

    /**
     * reads the farm and the role of [email] from the table ranch_members and keeps them on the phone. a reading that fails (no network, or the table
     * cannot be read) keeps what the phone knows
     */
    suspend fun refresh(client: SupabaseClient, db: LocalDb, email: String): FarmAccess? = try {
        //the policy of the table gives the members of the farms of the user; the rows of the user himself are picked here, whatever the letters are
        val rows = client.from("ranch_members").select(Columns.list("ranch_id", "user_email", "role", "created_at")).decodeList<FarmMemberDto>()
        val access = FarmAccess.choose(rows.map { FarmMember(it.ranch_id, it.user_email, it.role, parseTimestampMillis(it.created_at)) }, email)
        save(db, access)
        access
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "the farm of the user was not read", e)
        saved(db)
    }

    /** the rows of all the animals that [email] sees with [access], as the answers of the server (a list that is longer than one answer is read in pages) */
    suspend fun cowRows(client: SupabaseClient, email: String, access: FarmAccess?): List<PostgrestResult> {
        if (access?.seesWholeHerd != true) return client.allPages(COWS) { eq("user_id", email) }
        val farm = client.allPages(COWS) { eq("ranch_id", access.ranchId) }
        //animals without a farm (old rows that were not given one) stay with the user who added them, so nothing disappears from the list
        val loose = client.allPages(COWS) {
            exact("ranch_id", null)
            eq("user_id", email)
        }
        return farm + loose
    }

    /** true when an animal that came from the server by itself (a live change, the row [record]) is in the herd that [email] sees */
    fun includes(db: LocalDb, record: JsonObject, email: String): Boolean = FarmAccess.includes(
        saved(db), record["ranch_id"]?.jsonPrimitive?.contentOrNull, record["user_id"]?.jsonPrimitive?.contentOrNull, email
    )

    /**
     * the animals with the number [number] in the herd of the user, for finding a mother by her number: in the farm for an owner and a coordinator, and
     * when there is none there (or for everyone else) among the animals that [email] added
     */
    suspend fun cowsWithNumber(client: SupabaseClient, db: LocalDb, email: String, number: Int, columns: Columns): List<CowCalvingsDto> {
        val access = saved(db)
        if (access?.seesWholeHerd == true) {
            val inFarm = client.from(COWS).select(columns) {
                filter {
                    eq("ranch_id", access.ranchId)
                    eq("number", number)
                }
            }.decodeList<CowCalvingsDto>()
            if (inFarm.isNotEmpty()) return inFarm
        }
        return client.from(COWS).select(columns) {
            filter {
                eq("user_id", email)
                eq("number", number)
            }
        }.decodeList<CowCalvingsDto>()
    }
}
