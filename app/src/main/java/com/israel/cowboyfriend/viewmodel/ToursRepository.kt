package com.israel.cowboyfriend.viewmodel

import android.util.Log
import androidx.lifecycle.MutableLiveData
import com.israel.cowboyfriend.DB.RanchRoleDto
import com.israel.cowboyfriend.DB.TourFullDto
import com.israel.cowboyfriend.DB.TourRowDto
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.TourHistory
import com.israel.cowboyfriend.classes.TourHistoryItem
import com.israel.cowboyfriend.classes.TourState
import com.israel.cowboyfriend.classes.TourSummary
import com.israel.cowboyfriend.global.parseTimestampMillis
import com.israel.cowboyfriend.offline.LocalSummary
import com.israel.cowboyfriend.offline.LocalTour
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.longOrNull
import com.israel.cowboyfriend.offline.stringOrNull
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * the cattle tours (it was inside the view model): the state of the tour for the tour bar, starting and ending a tour, the summary of a tour and the
 * tour history. the tour is kept on the phone (see [LocalTour]) and its start and end wait in the outbox, so it also works without a network.
 * [email] is the e-mail of the logged in user; [cows] gives the list of the cows that is shown now (the cows that were seen are counted from it)
 */
class ToursRepository(
    private val scope: CoroutineScope,
    private val email: () -> String?,
    private val cows: () -> List<Cow>?
) {

    private val db get() = OfflineHub.db
    private val supabase get() = SupabaseProvider.get()

    //the tour of the logged in user: no open tour, or the open one with its progress; the cattle tour screen follows it
    val tourState = MutableLiveData<TourState>()

    /**
     * the tour bar follows the tour that is kept on the phone (see [LocalTour]): no tour, or the open one with the number of
     * the cows that were seen since it started, counted from the list on the phone. so it also works without a network
     */
    fun refreshLocalState() {
        val tour = LocalTour.get(db)
        tourState.postValue(if (tour != null && tour.isOpen) tour.state(cows() ?: emptyList()) else TourState())
    }

    //the last time the server was asked if a tour of this user is open (it is not asked after every change)
    private var lastTourCheckAt = 0L

    /**
     * loads the state of the tour from the phone. when there is a network and the phone has no tour, the server is asked once in
     * a while whether a tour of this user is open there (started on another device, or before the phone kept the tours): that
     * tour is taken over
     */
    fun dbLoadTourState() {
        refreshLocalState()
        val now = System.currentTimeMillis()
        if (!OfflineHub.network.online.value || LocalTour.get(db) != null || now - lastTourCheckAt < TOUR_CHECK_MILLIS) return
        lastTourCheckAt = now
        scope.launch(Dispatchers.IO) {
            if (SupabaseProvider.awaitLogin()) adoptServerTour()
        }
    }

    //a tour that is open on the server and not known to the phone becomes the tour of the phone
    suspend fun adoptServerTour() {
        if (LocalTour.get(db) != null) return
        val email = email()?.lowercase() ?: return
        val open = runCatching {
            supabase.from("tours").select(Columns.list("id", "started_at")) {
                filter {
                    eq("status", "open")
                    eq("started_by", email)
                }
            }.decodeList<TourRowDto>().firstOrNull()
        }.onFailure { Log.w("Tour", "the open tour was not read", it) }.getOrNull() ?: return
        if (LocalTour.get(db) != null) return
        LocalTour.save(db, LocalTour(open.id, open.id, parseTimestampMillis(open.started_at) ?: System.currentTimeMillis(), email, null))
        refreshLocalState()
    }

    /**
     * starts a tour (or continues the open one). the tour is kept on the phone at once and the start waits in the outbox to be
     * sent with the database function start_tour. [callback] gets true when the tour started. a tour that ended on the phone and
     * was not sent yet must be sent first, so a new tour needs a network in that case
     */
    fun dbStartTour(callback: (Boolean) -> Unit) {
        val email = email()?.lowercase()
        if (email == null) {
            callback(false)
            return
        }
        val existing = LocalTour.get(db)
        if (existing != null && existing.isOpen) {
            refreshLocalState()
            callback(true)
            return
        }
        fun startNow() {
            val tour = LocalTour(UUID.randomUUID().toString(), null, System.currentTimeMillis(), email, null)
            LocalTour.save(db, tour)
            db.enqueue(SyncEngine.OP_TOUR_START, JSONObject().put("localId", tour.localId))
            refreshLocalState()
            callback(true)
            OfflineHub.requestSync()
        }
        if (existing == null) {
            startNow()
            return
        }
        //the previous tour was ended on the phone and was not sent yet
        scope.launch(Dispatchers.IO) {
            if (OfflineHub.network.online.value) OfflineHub.engine.sync(announce = false)
            withContext(Dispatchers.Main) {
                if (LocalTour.get(db) == null) startNow() else callback(false)
            }
        }
    }

    /**
     * ends the tour. the tour of the phone ends at once: a temporary summary is made from the cows of the phone and the end waits
     * in the outbox to be sent with the database function end_tour (the server makes the real summary, which the tour history
     * shows). [callback] gets the summary, or null when the tour could not be ended. a tour of another cowboy (ended by a
     * coordinator) is ended on the server, so that needs a network
     */
    fun dbEndTour(tourId: String, callback: (TourSummary?) -> Unit) {
        val tour = LocalTour.get(db)
        if (tour != null && tour.isOpen && (tourId == tour.localId || tourId == tour.serverId)) {
            val endedAt = System.currentTimeMillis()
            val summary = LocalSummary.build(tour, cows() ?: db.allCows(), endedAt)
            tour.endedAt = endedAt
            LocalTour.save(db, tour)
            LocalTour.saveSummary(db, tour.localId, summary)
            tour.serverId?.let { LocalTour.saveSummary(db, it, summary) }
            db.enqueue(
                SyncEngine.OP_TOUR_END,
                JSONObject().put("localId", tour.localId).put("endedAt", endedAt).put("serverId", tour.serverId ?: "")
            )
            refreshLocalState()
            callback(TourSummary.fromJson(summary.toString()))
            OfflineHub.requestSync()
            return
        }
        scope.launch {
            val summary = runCatching {
                if (!OfflineHub.network.online.value || !SupabaseProvider.awaitLogin()) error("no network")
                val result = supabase.postgrest.rpc("end_tour", buildJsonObject { put("p_tour", tourId) })
                TourSummary.fromJson(result.data) ?: error("the summary is not a json object")
            }.onFailure { Log.e("Tour", "end failed", it) }.getOrNull()
            callback(summary)
        }
    }

    /**
     * the summary of a tour (also of an open one, "so far"), for the history list. the temporary summary of a tour that was ended
     * on the phone is returned from the phone; the others are read from the server. [callback] gets null on a failure
     */
    fun dbTourSummary(tourId: String, callback: (TourSummary?) -> Unit) {
        LocalTour.getSummary(db, tourId)?.let { TourSummary.fromJson(it) }?.let {
            callback(it)
            return
        }
        scope.launch {
            val summary = runCatching {
                if (!OfflineHub.network.online.value || !SupabaseProvider.awaitLogin()) error("no network")
                TourSummary.fromJson(supabase.postgrest.rpc("tour_summary", buildJsonObject { put("p_tour", tourId) }).data)
            }.onFailure { Log.e("Tour", "summary failed", it) }.getOrNull()
            callback(summary)
        }
    }

    /**
     * loads the tour history of the ranch (the last [limit] tours, newest first) and the role of the user. a coordinator
     * sees the tours of all the cowboys; a cowboy sees the tours of his ranch as the database allows. without a network the
     * history that was read the last time is shown. the tour of the phone that the server does not know yet is shown first.
     * [callback] gets null when there is nothing to show
     */
    fun dbLoadTourHistory(limit: Int = 60, callback: (TourHistory?) -> Unit) {
        val email = email()?.lowercase()
        if (email == null) {
            callback(null)
            return
        }
        scope.launch {
            //the server is read only when no start or end of a tour waits (it would not know that tour yet)
            val canRead = OfflineHub.network.online.value && db.ops().none { it.type == SyncEngine.OP_TOUR_START || it.type == SyncEngine.OP_TOUR_END }
            var history = if (canRead) runCatching { readHistory(email, limit) }
                .onFailure { Log.e("Tour", "history failed", it) }.getOrNull()?.also { cacheHistory(it) } else null
            if (history == null) history = cachedHistory(email)
            callback(withLocalTour(history, email))
        }
    }

    //the history of the server: the tours, and whether the user may end the tours of other cowboys
    private suspend fun readHistory(email: String, limit: Int): TourHistory {
        if (!SupabaseProvider.awaitLogin()) error("no login")
        val rows = supabase.from("tours").select {
            order("started_at", io.github.jan.supabase.postgrest.query.Order.DESCENDING)
            limit(limit.toLong())
        }.decodeList<TourFullDto>()
        val items = rows.map { row ->
            TourHistoryItem(
                id = row.id,
                startedBy = row.started_by.orEmpty(),
                startedAtMillis = parseTimestampMillis(row.started_at),
                endedAtMillis = parseTimestampMillis(row.ended_at),
                status = row.status ?: "closed",
                summaryJson = (row.summary as? JsonObject)?.toString()
            )
        }
        //my role: only a coordinator or an owner may end the tours of other cowboys
        val role = runCatching {
            supabase.from("ranch_members").select(Columns.list("role")) {
                filter { eq("user_email", email) }
            }.decodeList<RanchRoleDto>().mapNotNull { it.role }
        }.getOrDefault(emptyList())
        return TourHistory(items, email, role.any { it == "coordinator" || it == "owner" })
    }

    //the history that was read the last time is kept on the phone (also the summaries of the tours)
    private fun cacheHistory(history: TourHistory) {
        val items = JSONArray()
        for (item in history.items) {
            items.put(
                JSONObject().put("id", item.id).put("startedBy", item.startedBy).put("startedAt", item.startedAtMillis ?: JSONObject.NULL)
                    .put("endedAt", item.endedAtMillis ?: JSONObject.NULL).put("status", item.status)
                    .put("summary", item.summaryJson ?: JSONObject.NULL)
            )
        }
        db.kvSet("history_cache", JSONObject().put("items", items).put("canEndOthers", history.canEndOthers).toString())
    }

    private fun cachedHistory(email: String): TourHistory? = runCatching {
        val json = JSONObject(db.kvGet("history_cache") ?: return null)
        val array = json.getJSONArray("items")
        val items = (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            TourHistoryItem(o.getString("id"), o.optString("startedBy"), o.longOrNull("startedAt"), o.longOrNull("endedAt"),
                o.optString("status", "closed"), o.stringOrNull("summary"))
        }
        TourHistory(items, email, json.optBoolean("canEndOthers", false))
    }.getOrNull()

    //the tour of the phone (open, or ended and not sent yet) is shown first, in place of the tour of the server with the same number
    private fun withLocalTour(history: TourHistory?, email: String): TourHistory? {
        val tour = LocalTour.get(db) ?: return history
        val local = TourHistoryItem(
            id = tour.shownId, startedBy = tour.startedBy, startedAtMillis = tour.startedAt, endedAtMillis = tour.endedAt,
            status = if (tour.isOpen) "open" else "closed", summaryJson = LocalTour.getSummary(db, tour.localId)
        )
        val items = ArrayList<TourHistoryItem>(history?.items.orEmpty().filter { it.id != local.id })
        items.add(0, local)
        return TourHistory(items, email, history?.canEndOthers ?: false)
    }

    /**
     * the tour of the phone counts what changed in the cows (for its temporary summary): the cow that was changed, a comment that
     * was added, a cow that died. [before] is the cow as it was saved before this change
     */
    fun recordEdit(cow: Cow, before: Cow?) {
        val tour = LocalTour.get(db)?.takeIf { it.isOpen } ?: return
        cow.id?.let { tour.touched.add(it) }
        if (!cow.comment.isNullOrBlank() && cow.comment != before?.comment) tour.commentsAdded++
        if (cow.isCorpse && before?.isCorpse != true) tour.newCorpses++
        LocalTour.save(db, tour)
    }

    private companion object {
        //how long the app waits before it asks the server again whether a tour of the user is open there
        const val TOUR_CHECK_MILLIS = 60_000L
    }
}
