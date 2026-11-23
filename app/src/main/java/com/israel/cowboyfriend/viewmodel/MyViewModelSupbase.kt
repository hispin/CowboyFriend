package com.israel.cowboyfriend.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.core.text.isDigitsOnly
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.israel.cowboyfriend.DB.CowDto
import com.israel.cowboyfriend.DB.CalvingRowDto
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.classes.CowImageReplaceResult
import com.israel.cowboyfriend.DB.UsersInfoDto
import com.israel.cowboyfriend.DB.RanchRoleDto
import com.israel.cowboyfriend.DB.TourFullDto
import com.israel.cowboyfriend.DB.TourRowDto
import com.israel.cowboyfriend.classes.TourHistory
import com.israel.cowboyfriend.classes.TourHistoryItem
import com.israel.cowboyfriend.DB.UsersInfoMapElementsDto
import com.israel.cowboyfriend.classes.TourState
import com.israel.cowboyfriend.classes.TourSummary
import com.israel.cowboyfriend.global.parseTimestampMillis
import com.israel.cowboyfriend.global.toCalving
import com.israel.cowboyfriend.global.toEvent
import com.israel.cowboyfriend.global.toTreatment
import com.israel.cowboyfriend.DB.EventRowDto
import com.israel.cowboyfriend.DB.TreatmentRowDto
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.offline.EventJson
import com.israel.cowboyfriend.offline.TreatmentJson
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MapElement
import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CORPSE_TYPE
import com.israel.cowboyfriend.global.ALL_FIELDS_TYPE
import com.israel.cowboyfriend.global.COMMENT_TYPE
import com.israel.cowboyfriend.global.LAST_SEEN_AT_TYPE
import com.israel.cowboyfriend.global.MARKED_TAG_TYPE
import com.israel.cowboyfriend.global.TYPE_COW
import com.israel.cowboyfriend.global.WEANED_TYPE
import com.israel.cowboyfriend.global.LEFT_HERD_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.interfaces.CowStorageRespose
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import com.israel.cowboyfriend.global.CowListMerge
import com.israel.cowboyfriend.global.CowExtras
import com.israel.cowboyfriend.offline.CowRealtime
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import io.github.jan.supabase.storage.storage
import com.israel.cowboyfriend.offline.CowJson
import com.israel.cowboyfriend.offline.LocalDb
import com.israel.cowboyfriend.offline.LocalSummary
import com.israel.cowboyfriend.offline.LocalTour
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.SyncStatus
import com.israel.cowboyfriend.offline.longOrNull
import com.israel.cowboyfriend.offline.stringOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import org.json.JSONObject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.json.JSONArray
import java.io.File
import java.util.ArrayList
import java.util.UUID
import kotlin.collections.sortedBy
import kotlin.runCatching
import kotlin.text.toInt


class MyViewModelSupbase (application: Application) : AndroidViewModel(application) {

    //the one connection of the app (also used by the sync that runs in the background); it is safe to use before setSupabase()
    @get:JvmName("supabaseClient")
    private val supabase: SupabaseClient get() = SupabaseProvider.get()
    //the listeners of setSupabase() are started once
    private var listenersStarted = false
    private var realtimeJob: Job? = null
    //private var cowsDto:ArrayList<CowDto> ?=null
    var _cowsDetails = MutableLiveData<List<Cow>>()
    var cowsDetails:ArrayList<Cow>?=null
    //the treatments of the ranch (a treatment belongs to all the animals that got it, so they are one list and not a list of every animal): read from the
    //table treatments with the list of the cows, and kept on the phone. nothing shows them yet; an event is "treated" when one of them points to it
    var treatments: List<Treatment> = emptyList()
    var pageNum = MutableLiveData(0)
    var _farmName = MutableLiveData("")
    /**
     * set page number
     */
    fun setPageNum(num:Int){
        pageNum.postValue(num)
    }


    //the database of the phone, the sync and the network monitor (started once for the whole app)
    private val db: LocalDb get() = OfflineHub.db

    //the status of the work without a network (online, how many changes wait, ...) for the screens
    val syncStatus: LiveData<SyncStatus> = OfflineHub.status.asLiveData()

    //true when the saved login is not valid any more (for example the password was changed): the login screen has to be shown
    val needLogin = MutableLiveData<Boolean>()

    init {
        OfflineHub.init(application)
    }

    /**
     * set supabase
     */
    fun setSupabase() {
        if (listenersStarted) return
        listenersStarted = true

        //the user that is logged in is kept on the phone: after a long time without a network the saved login can be expired for
        //a while (it is refreshed when the network comes back) and the app must still work for the same user
        viewModelScope.launch {
            supabase.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> status.session.user?.email?.let { onUserKnown(it) }
                    is SessionStatus.NotAuthenticated -> {
                        //the login is not valid any more (the saved login was refused): the user has to log in again
                        if (db.kvGet("user_email") != null) {
                            db.kvSet("user_email", null)
                            needLogin.postValue(true)
                        }
                    }
                    else -> {}
                }
            }
        }
        //the sync changed the data on the phone: the list is read from the phone again; when everything was sent the server is read
        viewModelScope.launch {
            OfflineHub.dataChanged.collect {
                withContext(Dispatchers.IO) { loadCowsFromLocal() }
                refreshLocalTourState()
            }
        }
        viewModelScope.launch {
            OfflineHub.syncFinished.collect {
                withContext(Dispatchers.IO) { refreshFromServer() }
            }
        }
    }

    /** the user asked to send the waiting changes now (also the ones that gave up) */
    fun syncNow() {
        db.retryFailed()
        OfflineHub.requestSync()
    }

    //a user is logged in: another user than the one of the data on the phone starts from nothing, so nobody sees (or sends) the data of someone else
    private fun onUserKnown(email: String) {
        val owner = db.kvGet("owner")
        if (owner != null && !owner.equals(email, ignoreCase = true)) {
            db.wipe()
            cowsDetails = null
            _cowsDetails.postValue(emptyList())
        }
        db.kvSet("owner", email)
        db.kvSet("user_email", email)
    }

    fun getSupabase(): SupabaseClient {
        return supabase
    }

    /**
     * the e-mail of the logged in user. when the saved login is not usable for the moment (no network for a long time) it is the
     * last user that was logged in on this phone, so the app keeps working
     */
    fun currentEmail(): String? = supabase.auth.currentUserOrNull()?.email ?: db.kvGet("user_email")

    /**
     * get user name
     */
    fun getUserName():String{
        return currentEmail().toString()
    }


    /**
     * read the farm name (column "name") of the user from the table UsersInfo, by the email column.
     * the name is published in [_farmName] (the screens follow it) and also given to the callback;
     * the callback gets null when there is no such row or the request failed
     */
    fun dbGetFarmName(email: String, callback: (String?) -> Unit) {
        //the name that was read the last time is shown at once, so it is there also without a network
        val saved = db.kvGet("farm_name")?.takeIf { it.isNotBlank() }
        if (saved != null) _farmName.postValue(saved)
        if (!OfflineHub.network.online.value) {
            callback(saved)
            return
        }
        viewModelScope.launch {
            val name = runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                supabase.from("UsersInfo").select {
                    filter {
                        eq("email", email)
                    }
                }.decodeList<UsersInfoDto>().firstOrNull()?.name?.takeIf { it.isNotBlank() }
            }.getOrNull()
            //a user without a row in the table has no farm name: nothing is published
            if (name != null) {
                _farmName.postValue(name)
                db.kvSet("farm_name", name)
            }
            callback(name ?: saved)
        }
    }

    //the elements the user added to the map (column map_element of UsersInfo); the map screen follows it
    val _mapElements = MutableLiveData<List<MapElement>>()

    //reads the list of the map elements of the user from the database (suspend: the caller decides where to wait)
    private suspend fun readMapElements(email: String): List<MapElement> {
        return supabase.from("UsersInfo").select(Columns.list("map_element")) {
            filter {
                eq("email", email)
            }
        }.decodeList<UsersInfoMapElementsDto>().firstOrNull()?.mapElement.orEmpty()
    }

    /**
     * loads the map elements of the user and publishes them in [_mapElements]; a failure is only logged
     * (the map is still usable without the elements)
     */
    fun dbGetMapElements() {
        val email = currentEmail() ?: return
        //the elements that are saved on the phone are shown at once
        savedMapElements()?.let { _mapElements.postValue(it) }
        //the list of the server replaces them only when no change of the elements waits to be sent
        if (!OfflineHub.network.online.value || db.ops().any { it.type == SyncEngine.OP_MAP_ELEMENTS }) return
        viewModelScope.launch {
            runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                readMapElements(email)
            }
                .onSuccess {
                    if (db.ops().none { op -> op.type == SyncEngine.OP_MAP_ELEMENTS }) {
                        db.kvSet("map_elements", Json.encodeToString(it))
                        db.kvSet("map_elements_loaded", "1")
                        _mapElements.postValue(it)
                    }
                }
                .onFailure { Log.e("MapElements", "read failed", it) }
        }
    }

    //the map elements that were saved on the phone (null when they were never saved)
    private fun savedMapElements(): List<MapElement>? =
        db.kvGet("map_elements")?.let { runCatching { Json.decodeFromString<List<MapElement>>(it) }.getOrNull() }

    /**
     * changes the list of the map elements: [change] makes the new list from the list on the phone, the new list is saved on the
     * phone and shown at once, and it waits in the outbox to be written to the column map_element of the server (a newer change
     * replaces a waiting one). [callback] gets true when the new list was saved on the phone
     */
    fun dbChangeMapElements(change: (List<MapElement>) -> List<MapElement>, callback: (Boolean) -> Unit) {
        val email = currentEmail()
        if (email == null) {
            callback(false)
            return
        }
        val updated = change(_mapElements.value ?: savedMapElements().orEmpty())
        val text = Json.encodeToString(updated)
        db.kvSet("map_elements", text)
        _mapElements.postValue(updated)
        db.deleteOpsOfType(SyncEngine.OP_MAP_ELEMENTS)
        db.enqueue(
            SyncEngine.OP_MAP_ELEMENTS,
            //"merge": the list of the server was never read on this phone, so the sync adds the elements that the server holds
            JSONObject().put("email", email).put("elements", text).put("merge", db.kvGet("map_elements_loaded") == null)
        )
        callback(true)
        OfflineHub.requestSync()
    }

    /**
     * takes the place of [cow] off the map (a long press on its pin): it has no place any more, so no pin is drawn for it. the animal is not deleted. saved on the
     * phone at once and sent like every change. [callback] gets true when it was saved on the phone
     */
    fun dbClearCowLocation(cow: Cow, callback: (Boolean) -> Unit) {
        cow.latitude = null
        cow.longitude = null
        cow.location_updated_at = null
        dbUpdateCowDetails(cow, com.israel.cowboyfriend.global.CLEAR_LOCATION_TYPE, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) = callback(result == 1)
        })
    }

    // ----- the grazing areas (pastures) drawn on the map -----

    //the grazing areas of the ranch; the map screen follows it. kept on the phone (the key "pastures") and in the table pastures (supabase/pastures.sql)
    val _pastures = MutableLiveData<List<com.israel.cowboyfriend.classes.Pasture>>()

    //the areas that were saved on the phone (null when they were never saved)
    private fun savedPastures(): List<com.israel.cowboyfriend.classes.Pasture>? =
        db.kvGet("pastures")?.let { runCatching { Json.decodeFromString<List<com.israel.cowboyfriend.classes.Pasture>>(it) }.getOrNull() }

    /**
     * shows the areas that are on the phone at once, and reads the list of the server when there is a network and no change of the areas waits to be
     * sent (the table may not exist yet: the areas of the phone stay). a failure is only logged
     */
    fun dbGetPastures() {
        savedPastures()?.let { _pastures.postValue(it) }
        if (!OfflineHub.network.online.value || db.ops().any { it.type == SyncEngine.OP_PASTURE_SAVE || it.type == SyncEngine.OP_PASTURE_DELETE }) return
        viewModelScope.launch {
            runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                supabase.from("pastures").select().decodeList<com.israel.cowboyfriend.classes.Pasture>()
            }
                .onSuccess { list ->
                    //a change that was made while the list was read wins: the list of the server is not used then
                    if (db.ops().none { it.type == SyncEngine.OP_PASTURE_SAVE || it.type == SyncEngine.OP_PASTURE_DELETE }) {
                        val shown = list.filter { !it.archived }
                        db.kvSet("pastures", Json.encodeToString(shown))
                        _pastures.postValue(shown)
                    }
                }
                .onFailure { Log.w("Pastures", "the pastures were not read", it) }
        }
    }

    /**
     * adds an area or replaces the one with the same id: saved on the phone and shown at once, and it waits in the outbox to be sent. [callback] gets true
     * when it was saved on the phone
     */
    fun dbSavePasture(pasture: com.israel.cowboyfriend.classes.Pasture, callback: (Boolean) -> Unit) {
        val list = _pastures.value ?: savedPastures().orEmpty()
        val updated = if (list.any { it.id == pasture.id }) list.map { if (it.id == pasture.id) pasture else it } else list + pasture
        db.kvSet("pastures", Json.encodeToString(updated))
        _pastures.postValue(updated)
        db.enqueue(SyncEngine.OP_PASTURE_SAVE, JSONObject().put("pasture", Json.encodeToString(pasture)))
        callback(true)
        OfflineHub.requestSync()
    }

    //deletes an area: gone from the phone and from the screen at once, and the deletion waits in the outbox to be sent
    fun dbDeletePasture(id: String, callback: (Boolean) -> Unit) {
        val updated = (_pastures.value ?: savedPastures().orEmpty()).filter { it.id != id }
        db.kvSet("pastures", Json.encodeToString(updated))
        _pastures.postValue(updated)
        db.enqueue(SyncEngine.OP_PASTURE_DELETE, JSONObject().put("id", id))
        callback(true)
        OfflineHub.requestSync()
    }

    //the heat map of the map screen: the mode asked by the ranch dashboard (HEAT_OFF / HEAT_ALL / HEAT_ATTENTION), read by the
    //map screen when it is shown
    var pendingHeatMode = HEAT_OFF

    companion object {
        //what is read of the calvings and of the treatments: all the columns that the classes use, and the rows of the link tables (a calving with its
        //calves, a treatment with its animals and its events) in the same request: PostgREST finds the link table by its foreign key
        private const val CALVINGS_WITH_CALVES =
            "id,mother_id,calf_id,calved_at,difficulty,calf_outcome,recorded_by,created_at,sire_id,litter_size,latitude,longitude,notes," +
                "calving_calves(calf_id)"
        private const val TREATMENTS_WITH_LINKS = "*,treatment_animals(animal_id),treatment_events(event_id)"

        const val HEAT_OFF = 0
        const val HEAT_ALL = 1
        const val HEAT_ATTENTION = 2
        //how long the app waits before it asks the server again whether a tour of the user is open there
        private const val TOUR_CHECK_MILLIS = 60_000L
        //a list that was read less than this ago is not read again when the channel of the changes is joined for the first time
        private const val RECENT_READ_MILLIS = 10_000L
        //the wait before the list is read again after a change that the row alone cannot show (a new calving)
        private const val SERVER_READ_DELAY_MILLIS = 1_500L
    }

    //the tour of the logged in user: no open tour, or the open one with its progress; the cattle tour screen follows it
    val _tourState = MutableLiveData<TourState>()

    /**
     * the tour bar follows the tour that is kept on the phone (see [LocalTour]): no tour, or the open one with the number of
     * the cows that were seen since it started, counted from the list on the phone. so it also works without a network
     */
    private fun refreshLocalTourState() {
        val tour = LocalTour.get(db)
        val cows = cowsDetails ?: emptyList()
        _tourState.postValue(if (tour != null && tour.isOpen) tour.state(cows) else TourState())
    }

    //the last time the server was asked if a tour of this user is open (it is not asked after every change)
    private var lastTourCheckAt = 0L

    /**
     * loads the state of the tour from the phone. when there is a network and the phone has no tour, the server is asked once in
     * a while whether a tour of this user is open there (started on another device, or before the phone kept the tours): that
     * tour is taken over
     */
    fun dbLoadTourState() {
        refreshLocalTourState()
        val now = System.currentTimeMillis()
        if (!OfflineHub.network.online.value || LocalTour.get(db) != null || now - lastTourCheckAt < TOUR_CHECK_MILLIS) return
        lastTourCheckAt = now
        viewModelScope.launch(Dispatchers.IO) {
            if (SupabaseProvider.awaitLogin()) adoptServerTour()
        }
    }

    //a tour that is open on the server and not known to the phone becomes the tour of the phone
    private suspend fun adoptServerTour() {
        if (LocalTour.get(db) != null) return
        val email = currentEmail()?.lowercase() ?: return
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
        refreshLocalTourState()
    }

    /**
     * starts a tour (or continues the open one). the tour is kept on the phone at once and the start waits in the outbox to be
     * sent with the database function start_tour. [callback] gets true when the tour started. a tour that ended on the phone and
     * was not sent yet must be sent first, so a new tour needs a network in that case
     */
    fun dbStartTour(callback: (Boolean) -> Unit) {
        val email = currentEmail()?.lowercase()
        if (email == null) {
            callback(false)
            return
        }
        val existing = LocalTour.get(db)
        if (existing != null && existing.isOpen) {
            refreshLocalTourState()
            callback(true)
            return
        }
        fun startNow() {
            val tour = LocalTour(UUID.randomUUID().toString(), null, System.currentTimeMillis(), email, null)
            LocalTour.save(db, tour)
            db.enqueue(SyncEngine.OP_TOUR_START, JSONObject().put("localId", tour.localId))
            refreshLocalTourState()
            callback(true)
            OfflineHub.requestSync()
        }
        if (existing == null) {
            startNow()
            return
        }
        //the previous tour was ended on the phone and was not sent yet
        viewModelScope.launch(Dispatchers.IO) {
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
            val summary = LocalSummary.build(tour, cowsDetails ?: db.allCows(), endedAt)
            tour.endedAt = endedAt
            LocalTour.save(db, tour)
            LocalTour.saveSummary(db, tour.localId, summary)
            tour.serverId?.let { LocalTour.saveSummary(db, it, summary) }
            db.enqueue(
                SyncEngine.OP_TOUR_END,
                JSONObject().put("localId", tour.localId).put("endedAt", endedAt).put("serverId", tour.serverId ?: "")
            )
            refreshLocalTourState()
            callback(TourSummary.fromJson(summary.toString()))
            OfflineHub.requestSync()
            return
        }
        viewModelScope.launch {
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
        viewModelScope.launch {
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
        val email = currentEmail()?.lowercase()
        if (email == null) {
            callback(null)
            return
        }
        viewModelScope.launch {
            //the server is read only when no start or end of a tour waits (it would not know that tour yet)
            val canRead = OfflineHub.network.online.value && db.ops().none { it.type == SyncEngine.OP_TOUR_START || it.type == SyncEngine.OP_TOUR_END }
            var history = if (canRead) runCatching {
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
                TourHistory(items, email, role.any { it == "coordinator" || it == "owner" })
            }.onFailure { Log.e("Tour", "history failed", it) }.getOrNull()?.also { cacheHistory(it) } else null
            if (history == null) history = cachedHistory(email)
            callback(withLocalTour(history, email))
        }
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
     * checks whether the user is logged in. a user that was logged in on this phone stays logged in without a network (the saved
     * login is refreshed when the network comes back), so that is answered at once; otherwise it waits until the saved session
     * was loaded (checking before that would wrongly say "not logged in" right after the app starts)
     */
    fun checkSession(callback: (Boolean) -> Unit) {
        if (db.kvGet("user_email") != null) {
            callback(true)
            return
        }
        viewModelScope.launch {
            runCatching { supabase.auth.awaitInitialization() }
            callback(isSessionGetSupabase())
        }
    }
    /**
     * check if session is get (the user of this phone counts also while the saved login is being refreshed)
     */
    fun isSessionGetSupabase(): Boolean {
        return supabase.auth.currentSessionOrNull()!=null || db.kvGet("user_email") != null
    }


    /**
     * login with email and password
     */
    fun login(email: String, password: String,cowRepositoryCallback: CowRepositoryCB) {
        viewModelScope.launch {
            runCatching {
                supabase.auth.signInWith(Email) {
                    this.email=email
                    this.password=password
                }
            }.onSuccess {
                val session=supabase.auth.currentSessionOrNull()
                val user=supabase.auth.currentUserOrNull()
                cowRepositoryCallback.onRequestResult(1)
                // use session / user here
            }.onFailure { error ->
                // show error.message to the user
                cowRepositoryCallback.onRequestResult(0)
            }
        }
    }


//    /**
//     * log in
//     */
//    fun login1(email: String, password: String,cowRepositoryCallback: CowRepositoryCB) {
//
//        viewModelScope.launch {
//            try {
//
//                var user=supabase.auth.currentSessionOrNull()
//
//                supabase.auth.signInWith(Email) {
//                    _email = email
//                    _password=password
//                }.
//
//                user=supabase.auth.currentSessionOrNull()
//                if(user!=null){
//                    cowRepositoryCallback.onRequestResult(1)
//                }else {
//                    cowRepositoryCallback.onRequestResult(0)
//                }
//                //configTabs()
//
//                //val cows=supabase.from("CowDetails").select().decodeList<CowDetails>()
//
//                //val users=supabase.postgrest["CowDetails"].select().decodeList<CowDetails>()
//                //val num=10
//            } catch (ex: Exception) {
//                print(ex)
//                cowRepositoryCallback.onRequestResult(0)
//            }
//        }
//    }

//    /**
//     * log in
//     */
//    fun login(cowRepositoryCallback: CowRepositoryCB) {
//        viewModelScope.launch {
//            try {
//
//                var user=supabase.auth.currentSessionOrNull()
//
//                supabase.auth.signInWith(Email) {
//                    email="hag.swead@gmail.com"
//                    password="ringo1234"
//                }
//
//                user=supabase.auth.currentSessionOrNull()
//                if(user!=null){
//                    cowRepositoryCallback.onRequestResult(1)
//                }else {
//                    cowRepositoryCallback.onRequestResult(0)
//                }
//                //configTabs()
//
//                //val cows=supabase.from("CowDetails").select().decodeList<CowDetails>()
//
//                //val users=supabase.postgrest["CowDetails"].select().decodeList<CowDetails>()
//                //val num=10
//            } catch (ex: Exception) {
//                print(ex)
//                cowRepositoryCallback.onRequestResult(0)
//            }
//        }
//    }

//    /**
//     * get details of all cows
//     */
//    fun getCowsDetails(cowRepositoryCBselect: CowRepositoryCBselect) {
//        runBlocking {
//            try {
//                val cows=supabase.from("CowDetails").select().decodeList<CowDto>()
//                cowRepositoryCBselect.onRequestResult(ArrayList(cows))
//            }catch (ex: Exception){
//                print(ex)
//                cowRepositoryCBselect.onRequestResult(ArrayList(emptyList()))
//            }
//        }
//    }

    /**
     * the list of the cows is published again (after a change on the phone, or after the sync changed the data); the tour bar
     * follows it, because the cows that were seen are counted from the list
     */
    private fun publishCows() {
        localChanges++
        //a change of the animals (a weaning, a calving, a pregnancy, a birthday of 3 years) may move an animal to another stage: it is done before the list is published
        if (applyStages()) cowsDetails?.let { nameTheMothers(it) }
        _cowsDetails.postValue(cowsDetails?.toList())
        refreshLocalTourState()
    }

    // ----- the stages of the animals (the document "טבלת המעברים") -----

    //true after the events of the animals were read from the server in this run: only then is "not pregnant" known, and a first-cow may go back to a heifer
    @Volatile private var eventsKnown = false
    //the moving of the animals to their stages is not entered again while it runs (every move is a change of an animal that publishes the list)
    private var applyingStages = false

    /**
     * moves every animal of the list to the stage that [CowStages.derive] says (a weaned calf to a heifer or a breeding calf, a heifer that is pregnant or
     * nursing to a first-cow, a first-cow that is neither back to a heifer, a heifer or a first-cow of 3 years to a cow). a move is a change of the type of
     * the animal: saved on the phone and sent like every change. gives back true when an animal moved
     */
    private fun applyStages(): Boolean {
        val list = cowsDetails ?: return false
        if (applyingStages) return false
        applyingStages = true
        try {
            val nursing = Mom.nursingMotherIds(list)
            val now = System.currentTimeMillis()
            var moved = false
            for (cow in ArrayList(list)) {
                if (cow.id == null) continue
                val target = CowStages.derive(cow, cow.id in nursing, eventsKnown, now) ?: continue
                val stored = CowLabels.storedType(target) ?: continue
                dbUpdateCowDetails(cow.convertTo(stored), TYPE_COW)
                moved = true
            }
            return moved
        } finally {
            applyingStages = false
        }
    }

    /**
     * the user moves an animal to a stage (the actions "make it a bull", "castration" and "fix the status"): the type of the animal is changed, saved on the
     * phone and sent. [callback] gets 1 when it was saved on the phone
     */
    fun dbSetStage(cow: Cow, type: Int, callback: CowRepositoryCB? = null) {
        val stored = CowLabels.storedType(type)
        if (stored == null) {
            callback?.onRequestResult(0)
            return
        }
        dbUpdateCowDetails(cow.convertTo(stored), TYPE_COW, callback)
    }

    /**
     * undoes a weaning: the animal is a calf again (a new Calf object, not weaned), so its mother is nursing again. the type and the day of the weaning
     * (weaned_at, which the server kept) are saved in two changes, because each type of update writes its own columns
     */
    fun dbUnwean(cow: Cow, callback: CowRepositoryCB? = null) {
        val stored = CowLabels.storedType(CowLabels.TYPE_CALF)
        if (stored == null) {
            callback?.onRequestResult(0)
            return
        }
        val calf = cow.convertTo(stored)
        (calf as? Calf)?.weanedAt = null
        dbUpdateCowDetails(calf, TYPE_COW)
        dbUpdateCowDetails(calf, WEANED_TYPE, callback)
    }

    /**
     * get details of all cows: the cows that are saved on the phone are shown at once (also without a network), then the waiting
     * changes are sent and, when nothing waits any more, the list is read from the server and saved on the phone
     */
    fun dbGetCowsDetails() {
        if (cowsDetails.isNullOrEmpty()) loadCowsFromLocal()
        viewModelScope.launch(Dispatchers.IO) { refreshFromServer() }
    }

    //publishes the cows that are saved on the phone (nothing when the app was never online with this user)
    private fun loadCowsFromLocal() {
        //the treatments that were read the last time (they are not in the json of a cow)
        treatments = TreatmentJson.listFromText(db.kvGet("treatments"))
        //an animal that left the herd is not shown
        val saved = ArrayList(db.allCows().filter { it.leftHerdAt == null })
        if (saved.isEmpty()) return
        val sorted = ArrayList(sortByCalfNumber(saved) ?: saved)
        nameTheMothers(sorted)
        cowsDetails = sorted
        linkTreatments(sorted)
        //the stages that the data says (a weaned calf, a heifer of 3 years, a pregnant heifer): only moves forward here, the events were not read in this run
        if (applyStages()) nameTheMothers(sorted)
        _cowsDetails.postValue(sorted.toList())
        refreshLocalTourState()
    }

    //the list is read from the server by one request at a time
    private val pullMutex = Mutex()

    /**
     * with a network: the waiting changes are sent first (the list of the server must not replace a change that was not sent),
     * and when they are all sent the list is read from the server
     */
    private suspend fun refreshFromServer() = pullMutex.withLock {
        if (!OfflineHub.network.online.value) return@withLock
        if (!OfflineHub.engine.sync(announce = false)) return@withLock
        pullCows()
    }

    //reads the cows of the logged in user from the table, saves them on the phone and publishes them in _cowsDetails
    //counts the changes the user makes to the list on the phone: a reading of the server that began before a change is dropped, so it cannot undo it
    @Volatile private var localChanges = 0

    private suspend fun pullCows() {
        val changesAtStart = localChanges
        if (!SupabaseProvider.awaitLogin()) return
        val email = currentEmail() ?: return
        try {
            val result = supabase.from("CowDetails").select(){
                filter {
                    eq("user_id", email)
                }
            }

            //get the identity ids for each row and the add it to main array
            val jsonArray =JSONArray(result.data)
            val strArr =ArrayList<String>()
            //the created_at column (the birth date) of each row, in the same order
            val createdArr = ArrayList<String?>()
            //the health problems (column health_issues, a json array of codes) of each row, in the same order; read from the
            //raw json so the app also works before the column exists
            val healthArr = ArrayList<List<String>>()
            val momIdArr = ArrayList<Int?>()
            //the columns of an animal that came from outside (where it came from, the purchase...), read from the raw json for the same reason
            val extrasArr = ArrayList<CowExtras>()
            for (i in 0 until jsonArray.length()){
                val jsonObject = jsonArray.getJSONObject(i)
                val id = jsonObject.getString("id")
                strArr.add(id)
                extrasArr.add(CowExtras.fromJson(jsonObject))
                createdArr.add(if (jsonObject.isNull("created_at")) null else jsonObject.getString("created_at"))
                val health = jsonObject.optJSONArray("health_issues")
                healthArr.add(if (health == null) emptyList() else (0 until health.length()).map { health.getString(it) })
                //the id of the mother of a calf (column mom_id), read from the raw json so the app also works before the column exists
                momIdArr.add(if (jsonObject.isNull("mom_id")) null else jsonObject.optInt("mom_id", -1).takeIf { it >= 0 })
            }

            val cowsDto=result.decodeList<CowDto>()
            val fresh = ArrayList<Cow>()

            for ((idx, item) in cowsDto.withIndex()) {
                //a row is turned into a cow in one place (buildCow), the same way as when a change comes from the server
                fresh.add(
                    buildCow(item, strArr[idx], createdArr.getOrNull(idx), healthArr.getOrNull(idx).orEmpty(), momIdArr.getOrNull(idx))
                        .also { extrasArr.getOrNull(idx)?.applyTo(it) }
                )
            }

            //sort by calf number
            //the animals that left the herd (sold, given away) stay in the table but are not shown, so their mothers are not "calving" any more
            val inHerd = ArrayList(fresh.filter { it.leftHerdAt == null })
            val sorted = ArrayList(sortByCalfNumber(inHerd) ?: inHerd)
            nameTheMothers(sorted)
            //how the last calving of every mother went (the table calvings may not exist yet: then nothing is shown)
            runCatching { loadCalvings(sorted) }.onFailure {
                Log.w("Calvings", "the calvings were not read", it)
                //a read that failed (no network) must not wipe what the phone knows: the calvings of the last list stay
                keepCalvingsFromPrevious(sorted)
            }
            //the events and the treatments (the tables may not exist yet: then there are none, and the health problems of the cows work as before)
            var eventsRead = true
            runCatching { loadEvents(sorted) }.onFailure {
                eventsRead = false
                Log.w("Events", "the events were not read", it)
                keepEventsFromPrevious(sorted)
            }
            runCatching { loadTreatments() }.onFailure { Log.w("Events", "the treatments were not read", it) }
            linkTreatments(sorted)
            //the list is put in place on the main thread, where the changes of the user are made (a tap on an animal), so a change cannot slip in between the
            //check and the replacing: a tap while the list was being read made the animal go back to what the server held (and lose the day before its "seen today")
            val applied = withContext(Dispatchers.Main) {
                //a change was made while the list was read (waiting to be sent, or made after the reading began): the list of the phone is the truth, the
                //list of the server is dropped
                if (db.pendingCount() > 0 || localChanges != changesAtStart) return@withContext false
                //the day before a "seen today" (for the undo, kept on the phone only) stays while the day of the sighting is the same
                val previousById = cowsDetails.orEmpty().associateBy { it.id }
                for (cow in sorted) previousById[cow.id]?.let { old ->
                    if (old.last_seen_at == cow.last_seen_at) { cow.prevSeenKnown = old.prevSeenKnown; cow.prevSeenAt = old.prevSeenAt }
                }
                db.replaceAllCows(sorted)
                cowsDetails = sorted
                //the events were read from the server in this run: "not pregnant" is known now, so a first-cow may go back to a heifer. the animals move to the stages
                //that the data says (a weaned calf, a heifer of 3 years, a pregnant heifer)
                eventsKnown = eventsRead
                if (applyStages()) nameTheMothers(sorted)
                _cowsDetails.postValue(sorted.toList())
                true
            }
            if (!applied) {
                //a change of the phone came in while reading: it is read again a little later (the changes that wait are sent first)
                if (db.pendingCount() == 0) scheduleServerRead()
                return
            }
            db.kvSet("last_pull", System.currentTimeMillis().toString())
            refreshLocalTourState()
            adoptServerTour()
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            Log.w("Offline", "the list of the cows was not read", ex)
        }
    }

    /**
     * reads the events of the ranch (the table events, see supabase/events.sql) and gives every animal in [cows] its events, the latest
     * first. all of them are read at once, in one request, like the calvings. an animal without an event gets an empty list; an event of a
     * kind that this version does not know is skipped
     */
    private suspend fun loadEvents(cows: List<Cow>) {
        val rows = supabase.from("events").select().decodeList<EventRowDto>()
        Log.d("Events", "the events were read: ${rows.size} rows")
        val byAnimal = rows.mapNotNull { it.toEvent() }.groupBy { it.animalId }
        for (cow in cows) cow.events = byAnimal[cow.id]?.sortedByDescending { it.openedAt } ?: emptyList()
    }

    /**
     * reads the treatments of the ranch (the table treatments) and keeps them on the phone; they are one list for the whole ranch, because
     * a treatment that was given to a group belongs to all the animals of it
     */
    private suspend fun loadTreatments() {
        //the animals and the events of every treatment are read with it (the tables treatment_animals and treatment_events, embedded: one request);
        //without those tables (herd_model_v2.sql was not run) the treatments are read with the arrays that they hold
        val rows = runCatching {
            supabase.from("treatments").select(Columns.raw(TREATMENTS_WITH_LINKS)).decodeList<TreatmentRowDto>()
        }.getOrElse {
            Log.w("Events", "the treatments with their links were not read, the arrays are read", it)
            supabase.from("treatments").select().decodeList<TreatmentRowDto>()
        }
        val fromServer = rows.map { it.toTreatment() }
        //a treatment that was added on the phone and was not sent yet is not on the server: it stays (and the phone's copy wins over the server's)
        val waiting = db.ops().filter { it.type == SyncEngine.OP_TREATMENT_SAVE }.mapNotNull { op ->
            runCatching { TreatmentJson.fromJson(op.payload.getJSONObject("treatment")) }.getOrNull()
        }
        treatments = waiting + fromServer.filter { server -> waiting.none { it.id == server.id } }
        db.kvSet("treatments", TreatmentJson.listToText(treatments))
    }

    /**
     * gives every animal of [cows] the treatments that point to it or to one of its events (the same [Treatment] objects, picked from the list of
     * the ranch): an event is treated when one of them points to it. it is done again whenever the treatments or the events change
     */
    private fun linkTreatments(cows: List<Cow>? = cowsDetails) {
        if (cows == null) return
        for (cow in cows) {
            val animalId = cow.id
            val eventIds = cow.events.mapNotNull { it.id }.toSet()
            cow.treatments = treatments.filter { treatment ->
                //an id that only the phone knew (an animal added offline) is the id of the server once it was sent: both count
                (animalId != null && treatment.animalIds.any { (db.resolveId(it) ?: it) == animalId }) || treatment.eventIds.any { it in eventIds }
            }
        }
    }

    //a read of the calvings or the events that failed (for example without a network) does not wipe them: the ones of the list that was
    //shown before stay on the animals of the new list (found by id)
    private fun keepCalvingsFromPrevious(fresh: List<Cow>) {
        val previous = cowsDetails?.associateBy { it.id } ?: return
        for (cow in fresh) {
            val old = previous[cow.id]
            if (cow is Mom && old is Mom) {
                cow.calvings = old.calvings
                cow.lastCalvingAt = old.lastCalvingAt
                cow.lastCalvingDifficulty = old.lastCalvingDifficulty
                cow.hardCalvings = old.hardCalvings
            }
        }
    }

    private fun keepEventsFromPrevious(fresh: List<Cow>) {
        val previous = cowsDetails?.associateBy { it.id } ?: return
        for (cow in fresh) previous[cow.id]?.let { cow.events = it.events }
    }

    /**
     * reads the calvings of the ranch and gives every mother in [cows] the day and the difficulty of her last calving and the
     * number of her hard calvings (see [CalvingDifficulty.isHard]); a cow without a calving is left as it is
     */
    private suspend fun loadCalvings(cows: List<Cow>) {
        //the calvings are read together with their calves (the table calving_calves, embedded: one request) and all the columns of the new
        //model. when the database does not have them yet (herd_model.sql / herd_model_v2.sql were not run) the columns of before are read, and
        //when even one of those is missing the three columns of the last calving, as before, so the last calving is still shown
        val rows = runCatching {
            supabase.from("calvings")
                .select(Columns.raw(CALVINGS_WITH_CALVES))
                .decodeList<CalvingRowDto>()
        }.getOrElse { first ->
            Log.w("Calvings", "the calvings with their calves were not read, the columns of before are read", first)
            runCatching {
                supabase.from("calvings")
                    .select(Columns.list("id", "mother_id", "calf_id", "calved_at", "difficulty", "calf_outcome", "recorded_by", "created_at"))
                    .decodeList<CalvingRowDto>()
            }.getOrElse {
                Log.w("Calvings", "the full columns of the calvings were not read, only the last calving is read", it)
                supabase.from("calvings").select(Columns.list("mother_id", "calved_at", "difficulty")).decodeList<CalvingRowDto>()
            }
        }
        val byMother = rows.groupBy { it.mother_id }
        for (cow in cows) {
            //only a mother has calvings
            if (cow !is Mom) continue
            val own = byMother[cow.id] ?: continue
            //the list of the calvings of the mother (the last calving, the hard ones and her calves are worked out from it by the day)
            cow.calvings = own.map { it.toCalving() }
            val last = own.maxByOrNull { parseTimestampMillis(it.calved_at) ?: 0L } ?: continue
            cow.lastCalvingAt = parseTimestampMillis(last.calved_at)
            cow.lastCalvingDifficulty = last.difficulty
            cow.hardCalvings = own.count { CalvingDifficulty.isHard(it.difficulty) }
        }
    }

    /**
     * the tour of the phone counts what changed in the cows (for its temporary summary): the cow that was changed, a comment that
     * was added, a cow that died. [before] is the cow as it was saved before this change
     */
    private fun recordTourEdit(cow: Cow, before: Cow?) {
        val tour = LocalTour.get(db)?.takeIf { it.isOpen } ?: return
        cow.id?.let { tour.touched.add(it) }
        if (!cow.comment.isNullOrBlank() && cow.comment != before?.comment) tour.commentsAdded++
        if (cow.isCorpse && before?.isCorpse != true) tour.newCorpses++
        LocalTour.save(db, tour)
    }

    /**
     * gives every calf the name of its mother in the format of the mother list of the new cow screen ("12-24", number and the
     * last two digits of the birth year). the mother is found by her id (column mom_id). a calf saved before that column existed
     * has only the mother number: its mother is the cow with that number that was born before the calf, when there is exactly
     * one such cow, otherwise only the number is shown
     */
    private fun nameTheMothers(cows: List<Cow>) {
        val byId = cows.filter { it.id != null }.associateBy { it.id }
        //the marks "mom seen, calf not" are worked out again below (see [Cow.momSeenCalfNot])
        for (cow in cows) { cow.momSeenCalfNot = false; cow.calfNotSeen = false; cow.calfSeenMomNot = false; cow.momNotSeen = false }
        val nowMillis = System.currentTimeMillis()
        for (calf in cows) {
            if (CowLabels.typeIndex(calf.cowType) != CowLabels.TYPE_CALF) {
                calf.momLabel = null
                continue
            }
            var mom = calf.momId?.let { byId[it] }
            if (mom == null && calf.number_mom != null) {
                val calfBorn = calf.created_at
                val candidates = cows.filter {
                    it.number == calf.number_mom &&
                        CowLabels.isFemaleBreeder(CowLabels.typeIndex(it.cowType)) &&
                        (calfBorn == null || it.created_at == null || it.created_at!! <= calfBorn)
                }
                mom = candidates.singleOrNull()
            }
            calf.momLabel = if (mom != null) CowLabels.momLabel(mom.number, mom.created_at) else calf.number_mom?.toString()
            //the mother was seen today and her calf (alive, not weaned) was not: both are marked, so the cards say it
            if (mom != null && !mom.isCorpse && !calf.isCorpse && !((calf as? Calf)?.isWeaned() ?: false) &&
                com.israel.cowboyfriend.global.CowIssues.isSeenToday(mom, nowMillis) && !com.israel.cowboyfriend.global.CowIssues.isSeenToday(calf, nowMillis)
            ) {
                calf.momSeenCalfNot = true
                mom.calfNotSeen = true
            }
            //the opposite: the calf was seen today and its mother was not
            if (mom != null && !mom.isCorpse && !calf.isCorpse && !((calf as? Calf)?.isWeaned() ?: false) &&
                com.israel.cowboyfriend.global.CowIssues.isSeenToday(calf, nowMillis) && !com.israel.cowboyfriend.global.CowIssues.isSeenToday(mom, nowMillis)
            ) {
                calf.calfSeenMomNot = true
                mom.momNotSeen = true
            }
        }
        //the mothers that are raising a calf (a living calf that is not weaned points to her): marked in the same pass, for the card and the filter
        val nursing = Mom.nursingMotherIds(cows)
        //the calves of every nursing mother, by the id of the mother: the animal the card of the mother links to
        val calvesOfMom = cows.filterIsInstance<Calf>()
            .filter { !it.isCorpse && !it.isWeaned() && it.id != null }
            .groupBy { it.momId }
        for (cow in cows) {
            cow.nursingCalves = if (cow is Mom && !cow.isCorpse && cow.id != null) {
                calvesOfMom[cow.id].orEmpty().sortedBy { it.created_at }.map { calf -> calf.id!! to (CowLabels.momLabel(calf.number, calf.created_at) ?: "-") }
            } else emptyList()
        }
        for (cow in cows) cow.isNursing = cow is Mom && !cow.isCorpse && cow.id != null && cow.id in nursing
    }

    /**
     * sort by number, and by the year of birth for animals with the same number
     */
    private fun sortByCalfNumber(cows: ArrayList<Cow>?): List<Cow>? {
        return cows?.sortedWith(com.israel.cowboyfriend.global.CowLabels.byNumberThenBirth)

    }


    /**
     * a cow was edited: the change is saved on the phone at once (the list shows it) and waits in the outbox to be sent to the
     * server, which happens now when there is a network, or when it comes back. [type] says which fields of [cow] were changed
     * (the constants of Consts.kt). [cowRepositoryCallback] gets 1 when the change was saved on the phone (0 when the cow has no id)
     */
    fun dbUpdateCowDetails(
        cow: Cow, type: Int,
        cowRepositoryCallback: CowRepositoryCB? = null
    ) {
        val id = cow.id
        if (id == null) {
            cowRepositoryCallback?.onRequestResult(0)
            return
        }
        localChanges++
        //the fields of the cow that go to the server, as the old code sent them (the problems are not here: they are events, added and closed by
        //dbAddEvent and dbCloseEvent)
        val fields = JSONObject()
        when (type) {
            CORPSE_TYPE -> fields.put("corpse", cow.isCorpse)
            LAST_SEEN_AT_TYPE -> {
                fields.put("last_seen_at", cow.last_seen_at ?: JSONObject.NULL)
                //with mom is a field of a calf only: the row of another animal keeps what it holds
                if (cow is Calf) fields.put("with_mom", cow.with_mom ?: JSONObject.NULL)
            }
            //the edit window of the cow card: all its editable fields are saved in one change
            ALL_FIELDS_TYPE -> {
                fields.put("corpse", cow.isCorpse)
                fields.put("last_seen_at", cow.last_seen_at ?: JSONObject.NULL)
                if (cow is Calf) fields.put("with_mom", cow.with_mom ?: JSONObject.NULL)
                fields.put("marked_tag", cow.isMarkedTag ?: JSONObject.NULL)
                fields.put("cow_type", cow.cowType ?: JSONObject.NULL)
                fields.put("comment", cow.comment ?: JSONObject.NULL)
                //the number of calvings is sent only when it was changed in the window
                if (cow is Mom && cow.calvingsChanged) fields.put("num_of_calvings", cow.num_of_calvings ?: JSONObject.NULL)
                //the location is sent only when it was updated in the window
                if (cow.latitude != null && cow.longitude != null) {
                    fields.put("latitude", cow.latitude)
                    fields.put("longitude", cow.longitude)
                    fields.put("location_updated_at", cow.location_updated_at ?: JSONObject.NULL)
                }
            }
            COMMENT_TYPE -> fields.put("comment", cow.comment ?: JSONObject.NULL)
            MARKED_TAG_TYPE -> fields.put("marked_tag", cow.isMarkedTag ?: JSONObject.NULL)
            TYPE_COW -> fields.put("cow_type", cow.cowType ?: JSONObject.NULL)
            //a calf was weaned: the day (the mother is not "calving" any more, see Mom.nursingMotherIds)
            WEANED_TYPE -> fields.put("weaned_at", (cow as? Calf)?.weanedAt?.let { com.israel.cowboyfriend.offline.LocalSummary.isoOf(it) } ?: JSONObject.NULL)
            //the place of the animal was taken off the map: the three columns of the place are cleared (the animal stays in the herd)
            com.israel.cowboyfriend.global.CLEAR_LOCATION_TYPE -> {
                fields.put("latitude", JSONObject.NULL)
                fields.put("longitude", JSONObject.NULL)
                fields.put("location_updated_at", JSONObject.NULL)
            }
            //the animal left the herd: the day and why; it is taken out of the list below
            LEFT_HERD_TYPE -> {
                fields.put("left_at", cow.leftHerdAt?.let { com.israel.cowboyfriend.offline.LocalSummary.isoOf(it) } ?: JSONObject.NULL)
                fields.put("left_reason", cow.leftHerdReason ?: JSONObject.NULL)
            }
        }

        //the tour of the phone counts what changed (the cow as it was saved before is compared with the new one)
        val savedBefore = db.getCow(id)
        recordTourEdit(cow, savedBefore)

        if (cow is Mom) cow.calvingsChanged = false
        cow.pendingSync = true
        //a cow whose type was changed is a new object (Cow.convertTo): it takes the place of the old one in the list
        cowsDetails?.let { list ->
            val index = list.indexOfFirst { it.id == id }
            if (index >= 0 && list[index] !== cow) list[index] = cow
        }
        db.saveCow(cow)
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
        //a calf that was with its mother today means that she was seen: when she is not marked as seen today, she is marked now (from the edit window and from the
        //note after a tap; it is obvious that she was there, and the mark of the calf and hers then agree)
        if ((type == LAST_SEEN_AT_TYPE || type == ALL_FIELDS_TYPE) && cow is Calf && !cow.isCorpse && cow.with_mom != null && cow.with_mom == cow.last_seen_at &&
            com.israel.cowboyfriend.global.CowIssues.isSeenToday(cow)) {
            val mom = momOf(cow, cowsDetails.orEmpty())
            if (mom != null && !mom.isCorpse && !com.israel.cowboyfriend.global.CowIssues.isSeenToday(mom)) {
                mom.markSeenNow()
                dbUpdateCowDetails(mom, LAST_SEEN_AT_TYPE)
            }
        }
        //a mother whose "seen today" was taken back: her calves that were marked "with mom" for today's visit were not with her (marking her had set it), so it goes
        //away from them too (without it a calf stayed "with mom" while its mother was not seen)
        //(only when she was seen today before this change and is not now: editing another field of a mother that was not seen leaves the calves as the user set them)
        if ((type == LAST_SEEN_AT_TYPE || type == ALL_FIELDS_TYPE) && cow is Mom && !com.israel.cowboyfriend.global.CowIssues.isSeenToday(cow) &&
            savedBefore != null && com.israel.cowboyfriend.global.CowIssues.isSeenToday(savedBefore)) {
            val calves = cowsDetails.orEmpty().filterIsInstance<Calf>().filter {
                !it.isCorpse && it.momId == id && it.with_mom != null && it.with_mom == it.last_seen_at && com.israel.cowboyfriend.global.CowIssues.isSeenToday(it)
            }
            for (calf in calves) {
                calf.with_mom = null
                dbUpdateCowDetails(calf, LAST_SEEN_AT_TYPE)
            }
        }
        //an animal that left the herd is not in the list any more (it stays on the server with its history)
        if (type == LEFT_HERD_TYPE) cowsDetails?.removeAll { it.id == id }
        //a weaned calf, or one that left, changes whether its mother is "calving": the marks of the list are worked out again
        if (type == LEFT_HERD_TYPE || type == WEANED_TYPE || type == LAST_SEEN_AT_TYPE || type == ALL_FIELDS_TYPE || type == CORPSE_TYPE) cowsDetails?.let { nameTheMothers(it) }
        linkTreatments()
        publishCows()
        cowRepositoryCallback?.onRequestResult(1)
        OfflineHub.requestSync()
    }

    /**
     * [cow] is deleted for good (the "delete" of the edit window): it is removed from the list and from the phone at once, the changes that wait to be sent
     * about it are dropped, and the deletion of its row, with its events and calvings, and of its picture from the storage waits in the outbox to be sent
     * (nothing is sent for a cow that was added on the phone and never sent). [callback] gets 1 when it was removed on the phone
     */
    fun dbDeleteCow(cow: Cow, callback: CowRepositoryCB? = null) {
        val id = cow.id
        if (id == null) {
            callback?.onRequestResult(0)
            return
        }
        val neverSent = db.dropOpsOfCow(id)
        db.deleteCow(id)
        cowsDetails?.let { list ->
            list.removeAll { it.id == id }
            nameTheMothers(list)
        }
        linkTreatments()
        publishCows()
        //a picture that is still a file of the phone (a cow that was just added) is not needed any more
        cow.image_url?.takeIf { it.isNotEmpty() && !it.startsWith("http") }?.let { runCatching { java.io.File(it).delete() } }
        if (!neverSent) {
            db.enqueue(
                SyncEngine.OP_COW_DELETE,
                JSONObject().put("cowId", id).put("imageUrl", cow.image_url ?: JSONObject.NULL)
            )
            OfflineHub.requestSync()
        }
        callback?.onRequestResult(1)
    }

    /**
     * the quick mark (the grid of the list): [cow] was seen now. it is saved on the phone at once and waits in the outbox to be sent, like every change
     * (the card changes in the same moment). "with mom" is not decided here (see [dbSetWithMom]). [callback] gets 1 when it was saved on the phone
     */
    fun dbQuickMarkSeen(cow: Cow, callback: CowRepositoryCB? = null) {
        val list = cowsDetails ?: run { callback?.onRequestResult(0); return }
        if (cow.isCorpse) { callback?.onRequestResult(0); return }
        val now = System.currentTimeMillis()
        val changed = ArrayList<Cow>()
        cow.markSeenNow(now)
        //"with mom" is not guessed: the mother may have been seen far from the calf. a quick mark leaves it as it is (not with mom for this visit), and the note
        //after the tap lets the user say that the calf was with her (see [dbSetWithMom])
        changed.add(cow)
        for (animal in changed) dbUpdateCowDetails(animal, LAST_SEEN_AT_TYPE, if (animal === cow) callback else null)
    }

    /**
     * the user says that [calf] (seen today) was with its mother for today's visit ([withMom] true) or not. it is saved like every change. a calf that was with its
     * mother means she was seen: see the rule in [dbUpdateCowDetails] that marks her
     */
    fun dbSetWithMom(calf: Calf, withMom: Boolean) {
        if (calf.isCorpse || !com.israel.cowboyfriend.global.CowIssues.isSeenToday(calf)) return
        calf.with_mom = if (withMom) calf.last_seen_at else null
        dbUpdateCowDetails(calf, LAST_SEEN_AT_TYPE)
    }

    //the mother of a calf in [list]: by the id of her row, or (a calf that has only her number) the one cow of that number that was born before the calf
    fun momOf(calf: Cow, list: List<Cow> = cowsDetails.orEmpty()): Cow? {
        calf.momId?.let { id -> list.firstOrNull { it.id == id }?.let { return it } }
        val number = calf.number_mom ?: return null
        val born = calf.created_at
        return list.filter { it.number == number && it is Mom && (born == null || it.created_at == null || it.created_at!! <= born) }.singleOrNull()
    }

    /**
     * a new event of [cow] (a medical problem, an injury, an attack, a death): it gets its id here (a uuid made on the phone, so a second try
     * of the sending does not make a second event), is added to the animal at once and waits in the outbox to be sent. a death also marks the
     * animal as a corpse (the list, the map and the numbers still use that mark). [cowRepositoryCallback] gets 1 when it was saved on the phone
     */
    fun dbAddEvent(cow: Cow, event: Event, cowRepositoryCallback: CowRepositoryCB? = null) {
        val id = cow.id
        if (id == null) {
            cowRepositoryCallback?.onRequestResult(0)
            return
        }
        val now = System.currentTimeMillis()
        val before = db.getCow(id)
        //an animal that has only the old column of problems (no events yet) has them moved to events first, so adding an event does not hide them
        val migrated = migrateLegacyProblems(cow, now)
        event.id = UUID.randomUUID().toString()
        event.animalId = id
        event.recordedBy = currentEmail()
        event.recordedAt = now
        cow.events = (listOf(event) + cow.events).sortedByDescending { it.openedAt }
        val becameCorpse = event is Death && !cow.isCorpse
        if (becameCorpse) cow.isCorpse = true
        commitEventChange(cow, listOf(event) + migrated, before, becameCorpse, cowRepositoryCallback)
    }

    /**
     * [event] of [cow] is over: it is closed today (a pregnancy ends), saved on the phone and sent. nothing happens to an event that is closed
     * already. [cowRepositoryCallback] gets 1 when it was saved on the phone
     */
    fun dbCloseEvent(cow: Cow, event: Event, cowRepositoryCallback: CowRepositoryCB? = null) {
        val id = cow.id
        if (id == null || !event.isOpen()) {
            cowRepositoryCallback?.onRequestResult(if (id == null) 0 else 1)
            return
        }
        val now = System.currentTimeMillis()
        val before = db.getCow(id)
        if (event is Pregnancy) event.end(null, now) else event.close(now)
        commitEventChange(cow, listOf(event), before, false, cowRepositoryCallback)
    }

    /**
     * the suspicion [event] of [cow] was decided: [confirmed] = the animal aborted (the suspicion is closed as confirmed and the pregnancy that it is
     * about ends), otherwise the suspicion was ruled out (only it is closed, the pregnancy goes on). saved on the phone and sent. nothing happens to
     * a suspicion that is closed already. [cowRepositoryCallback] gets 1 when it was saved on the phone
     */
    fun dbResolveSuspectedAbortion(cow: Cow, event: SuspectedAbortion, confirmed: Boolean, cowRepositoryCallback: CowRepositoryCB? = null) {
        val id = cow.id
        if (id == null || !event.isOpen()) {
            cowRepositoryCallback?.onRequestResult(if (id == null) 0 else 1)
            return
        }
        val before = db.getCow(id)
        val now = System.currentTimeMillis()
        val changed = PregnancyEvents.resolveSuspectedAbortion(cow, event, confirmed, now)
        //a confirmed abortion is also recorded as a calving without a calf (it is not counted in the number of calvings)
        if (confirmed && cow is Mom) addCalvingWithoutCalf(cow, CalvingOutcome.ABORTED, CalvingDifficulty.NONE, now)
        commitEventChange(cow, changed, before, false, cowRepositoryCallback)
    }

    //the problems of an animal that has no events yet (the column health_issues only) become events, the same way as when its edit window saves them
    private fun migrateLegacyProblems(cow: Cow, now: Long): List<Event> {
        if (cow.events.isNotEmpty() || cow.mirroredHealthIssues.isEmpty()) return emptyList()
        val codes = cow.mirroredHealthIssues
        val changes = HealthEvents.changes(cow, codes, now, currentEmail())
        HealthEvents.apply(cow, codes, changes)
        return changes.all()
    }

    /**
     * the common end of a change of the events of [cow]: [changed] are the events to send. the column health_issues (a copy of the problems that
     * the view cow_status of the server and older versions of the app read) is kept in step, a death sets the column corpse, the cow is saved on
     * the phone and shown, and everything waits in the outbox in the order it has to be sent (the cow, then its events)
     */
    private fun commitEventChange(cow: Cow, changed: List<Event>, before: Cow?, corpseChanged: Boolean, callback: CowRepositoryCB?) {
        val id = cow.id ?: return
        val codes = HealthEvents.codesOf(cow.events)
        val mirrorChanged = changed.any { it is MedicalProblem || it is Pregnancy } && codes != cow.mirroredHealthIssues
        if (mirrorChanged) cow.mirroredHealthIssues = codes
        val fields = JSONObject()
        if (corpseChanged) fields.put("corpse", cow.isCorpse)
        if (mirrorChanged) fields.put("health_issues", JSONArray(cow.mirroredHealthIssues))

        recordTourEdit(cow, before)
        cow.pendingSync = true
        db.saveCow(cow)
        if (fields.length() > 0) db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
        //every event is one change of its own (it is saved again as a whole, so sending it twice is the same)
        changed.forEach { db.enqueue(SyncEngine.OP_EVENT_SAVE, JSONObject().put("cowId", id).put("event", EventJson.toJson(it))) }
        linkTreatments()
        publishCows()
        callback?.onRequestResult(1)
        OfflineHub.requestSync()
    }

    /**
     * a new treatment or vaccine for [cow] (one animal; a treatment of several animals comes later): it gets its id here (a uuid made on the
     * phone), is added to the list of the treatments of the ranch at once and waits in the outbox to be sent. [treatment] may point to events
     * of the animal ([Treatment.eventIds]); without any it is a treatment of its own (a vaccine). [cowRepositoryCallback] gets 1 when it was
     * saved on the phone
     */
    fun dbAddTreatment(cow: Cow, treatment: Treatment, cowRepositoryCallback: CowRepositoryCB? = null) {
        val id = cow.id
        if (id == null) {
            cowRepositoryCallback?.onRequestResult(0)
            return
        }
        treatment.id = UUID.randomUUID().toString()
        treatment.animalIds = listOf(id)
        treatment.recordedBy = currentEmail()
        treatment.recordedAt = System.currentTimeMillis()
        treatments = listOf(treatment) + treatments
        db.kvSet("treatments", TreatmentJson.listToText(treatments))
        //the card shows the mark of a waiting change until it is sent
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(SyncEngine.OP_TREATMENT_SAVE, JSONObject().put("cowId", id).put("treatment", TreatmentJson.toJson(treatment)))
        linkTreatments()
        publishCows()
        cowRepositoryCallback?.onRequestResult(1)
        OfflineHub.requestSync()
    }

    /**
     * a new cow (a calf): it is added to the list on the phone at once, with a number that only the phone knows, and waits in the
     * outbox. when it is sent the picture goes to the storage, the row is made on the server, the mother gets one more calving
     * and the calving is recorded (see [SyncEngine]). a picture on the phone ([Cow.image_url] is a path of a file) is
     * shown until then. [cowRepositoryCallback] gets 1 when the cow was saved on the phone
     */
    fun dbInsertCowDetails(
        cow: Cow,
        cowRepositoryCallback: CowRepositoryCB
    ) {
        val localImage = cow.image_url?.takeIf { it.isNotBlank() && !it.startsWith("http") }
        val now = System.currentTimeMillis()
        cow.id = db.nextLocalId()
        cow.pendingSync = true
        cow.createdLocallyAt = now

        //the mother (if she was chosen) has one more calving, the list shows it before it is sent
        val list = cowsDetails ?: ArrayList<Cow>().also { cowsDetails = it }
        val birthDifficulty = (cow as? Calf)?.calvingDifficulty ?: CalvingDifficulty.NONE
        val mom = cow.momId?.let { momId -> list.firstOrNull { it.id == momId } } as? Mom
        if (mom != null) {
            //the calving is in the list of the mother at once (the calf has the id of the phone until it is sent; the list is read from
            //the table again after the sending). a twin (a calf of the same mother born the same day) joins the calving of the first calf: it is
            //one calving, so the number of her calvings, her last calving and her hard calvings do not change
            val isNewCalving = mom.addCalving(
                Calving(
                    motherId = mom.id, calvedAt = cow.created_at ?: now, difficulty = birthDifficulty,
                    outcome = CalvingOutcome.ALIVE, calfIds = listOfNotNull(cow.id), recordedBy = currentEmail(), recordedAt = now
                )
            )
            if (isNewCalving) {
                mom.num_of_calvings = (mom.num_of_calvings ?: 0) + 1
                mom.lastCalvingAt = cow.created_at ?: now
                mom.lastCalvingDifficulty = birthDifficulty
                if (CalvingDifficulty.isHard(birthDifficulty)) mom.hardCalvings++
            }
            db.saveCow(mom)
            //the calving ends the pregnancy of the mother (a twin does not: the pregnancy ended with the first calf)
            if (isNewCalving) {
                val ended = PregnancyEvents.endForCalving(mom, CalvingOutcome.ALIVE, cow.created_at ?: now)
                if (ended.isNotEmpty()) commitEventChange(mom, ended, db.getCow(mom.id ?: 0), false, null)
            }
        }

        //a calf added in the tour of the phone is counted in its summary
        LocalTour.get(db)?.takeIf { it.isOpen }?.let { tour ->
            tour.newCalves++
            tour.touched.add(cow.id ?: 0)
            LocalTour.save(db, tour)
        }

        //the events that the screen gave the new animal (a pregnancy, the problems that are known when it is added): each gets its id and its animal
        //here and is sent after the animal; the column of the problems is a copy of the open problems, as always
        val startEvents = cow.events
        startEvents.forEach {
            it.id = UUID.randomUUID().toString()
            it.animalId = cow.id
            it.recordedBy = currentEmail()
            it.recordedAt = now
        }
        if (startEvents.isNotEmpty()) cow.mirroredHealthIssues = HealthEvents.codesOf(startEvents)

        list.add(cow)
        cowsDetails = ArrayList(list.sortedWith(com.israel.cowboyfriend.global.CowLabels.byNumberThenBirth))
        nameTheMothers(cowsDetails!!)
        db.saveCow(cow)
        db.enqueue(
            SyncEngine.OP_COW_INSERT, JSONObject()
                .put("localId", cow.id)
                .put("cow", CowJson.toJson(cow))
                .put("imagePath", localImage ?: "")
                //the name of the picture in the storage is made now, so a second try of the sending writes the same file
                .put("uploadPath", UUID.randomUUID().toString() + "/image.jpg")
                .put("difficulty", birthDifficulty)
                .put("stage", 0)
        )
        //the copy of the problems and the events of the animal wait in the outbox after the animal (the id of the animal is the one of the server by then)
        if (startEvents.isNotEmpty()) {
            if (cow.mirroredHealthIssues.isNotEmpty()) {
                db.enqueue(
                    SyncEngine.OP_COW_UPDATE,
                    JSONObject().put("cowId", cow.id).put("fields", JSONObject().put("health_issues", JSONArray(cow.mirroredHealthIssues)))
                )
            }
            startEvents.forEach { db.enqueue(SyncEngine.OP_EVENT_SAVE, JSONObject().put("cowId", cow.id).put("event", EventJson.toJson(it))) }
        }
        publishCows()
        cowRepositoryCallback.onRequestResult(1)
        OfflineHub.requestSync()
    }

    /**
     * the picture of a new cow: it is copied to a file of the app and [cowStorageRespose] gets the path of the copy at once. the
     * picture goes to the storage later, with the cow, when there is a network (the name stays from the time the picture went to
     * the storage directly)
     */
    fun uploadCowImage(src: Uri?, context: Context, cowStorageRespose: CowStorageRespose) {
        val path = copyImageToLocal(src, context)
        if (path != null) cowStorageRespose.onRequestResult(path) else cowStorageRespose.onError()
    }

    /**
     * copies the picture that the camera took to a file of the app, so it is kept until it is sent (the camera file can be removed
     * by the phone). gives back the path of the copy, or null when it could not be copied
     */
    fun copyImageToLocal(src: Uri?, context: Context): String? = runCatching {
        val folder = File(context.filesDir, "offline_images").apply { mkdirs() }
        val file = File(folder, UUID.randomUUID().toString() + ".jpg")
        context.contentResolver.openInputStream(src!!)!!.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file.absolutePath
    }.onFailure { Log.e("Offline", "the picture was not copied", it) }.getOrNull()

    /**
     * records a calving whose calf was born dead (the calf is not registered in the app): the mother has one more calving on the
     * phone at once, and the calving (without a calf, with the difficulty) waits in the outbox. [callback] gets the new number of
     * calvings of the cow, or null when the cow is not known
     */
    fun dbRecordStillbirth(cowId: Int, difficulty: Int, callback: (Int?) -> Unit) =
        dbRecordCalvingWithoutCalf(cowId, CalvingOutcome.DEAD, difficulty, callback)

    /**
     * records a calving that gave no calf for the herd: a calf that was born dead, or an abortion ([outcome]). the calving is in the list of the mother
     * on the phone at once and waits in the outbox. a dead calf is counted in the number of calvings of the mother, an abortion is not. the pregnancy
     * that goes on ends with it (and a suspected abortion is decided, see [PregnancyEvents.endForCalving]). [callback] gets the number of calvings
     * of the cow after it, or null when the cow is not known
     */
    fun dbRecordCalvingWithoutCalf(cowId: Int, outcome: CalvingOutcome, difficulty: Int, callback: (Int?) -> Unit) {
        //only a mother has calvings
        val cow = (cowsDetails?.firstOrNull { it.id == cowId } ?: db.getCow(cowId)) as? Mom
        if (cow == null) {
            callback(null)
            return
        }
        val now = System.currentTimeMillis()
        val before = db.getCow(cowId)
        val newCount = addCalvingWithoutCalf(cow, outcome, difficulty, now)
        //the pregnancy ends with the calving (nothing is changed when she was not pregnant)
        val ended = PregnancyEvents.endForCalving(cow, outcome, now)
        if (ended.isNotEmpty()) {
            commitEventChange(cow, ended, before, false, null)
        } else {
            publishCows()
            OfflineHub.requestSync()
        }
        callback(newCount)
    }

    //puts a calving without a calf into the list of the mother on the phone and into the outbox; gives back the number of her calvings after it
    //(an abortion does not add to it). the mother is saved on the phone, the caller publishes the list
    private fun addCalvingWithoutCalf(cow: Mom, outcome: CalvingOutcome, difficulty: Int, now: Long): Int {
        val counted = outcome != CalvingOutcome.ABORTED
        val newCount = (cow.num_of_calvings ?: 0) + if (counted) 1 else 0
        cow.num_of_calvings = newCount
        cow.lastCalvingAt = now
        cow.lastCalvingDifficulty = difficulty
        if (CalvingDifficulty.isHard(difficulty)) cow.hardCalvings++
        //a calf born dead and an abortion have no row in the herd: the calving is in the list of the mother without a calf
        cow.calvings = cow.calvings + Calving(
            motherId = cow.id, calvedAt = now, difficulty = difficulty, outcome = outcome,
            recordedBy = currentEmail(), recordedAt = now
        )
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(
            SyncEngine.OP_STILLBIRTH,
            JSONObject().put("cowId", cow.id).put("difficulty", difficulty).put("calvedAt", now).put("stage", 0)
                .put("outcome", outcome.stored).put("countCalving", counted)
        )
        return newCount
    }

    /**
     * replaces the picture of the cow [cowId] with [file] (a jpg): the new picture is copied to the app and shown at once, and
     * the replace waits in the outbox: when it is sent the new picture goes to the storage, the cow points to it and the old
     * picture is deleted from the storage. [callback] gets the result on the phone (the answer of the server comes later)
     */
    fun dbReplaceCowImage(cowId: Int, file: File, callback: (CowImageReplaceResult) -> Unit) {
        val cow = cowsDetails?.firstOrNull { it.id == cowId } ?: db.getCow(cowId)
        val copy = if (cow == null) null else runCatching {
            val folder = File(getApplication<Application>().filesDir, "offline_images").apply { mkdirs() }
            File(folder, UUID.randomUUID().toString() + ".jpg").also { file.copyTo(it, overwrite = true) }
        }.onFailure { Log.e("Offline", "the picture was not copied", it) }.getOrNull()
        if (cow == null || copy == null) {
            callback(CowImageReplaceResult(ok = false, oldDeleted = false))
            return
        }
        cow.image_url = copy.absolutePath
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(
            SyncEngine.OP_IMAGE_REPLACE,
            JSONObject().put("cowId", cowId).put("imagePath", copy.absolutePath)
                .put("uploadPath", UUID.randomUUID().toString() + "/image.jpg").put("stage", 0)
        )
        publishCows()
        callback(CowImageReplaceResult(ok = true, oldDeleted = true))
        OfflineHub.requestSync()
    }

    /**
     * follows the table CowDetails on the server: a change that is made there (by another phone of the user, or in the database)
     * reaches the list at once, while the screen is open, and not only when the list is loaded (see CowRealtime). started once,
     * it waits by itself for the login and for a network
     */
    fun setListenerRealtimeCowDetails() {
        if (realtimeJob?.isActive == true) return
        realtimeJob = CowRealtime(
            client = { supabase },
            online = OfflineHub.network.online,
            onUpsert = { record -> onServerCowChanged(record) },
            onDelete = { id -> onServerCowDeleted(id) },
            onResync = { afterReconnect -> onRealtimeJoined(afterReconnect) }
        ).start(viewModelScope)
    }

    //how the rows that come from the server are read (the table has more columns than the app uses)
    private val rowJson = Json { ignoreUnknownKeys = true }

    /**
     * a cow, from the columns of its row: [item] holds the usual columns, the others are read from the raw row (they are not in
     * the dto, so the app also works before they exist). one place for the list that is read from the server and for a change that
     * comes from it
     */
    private fun buildCow(item: CowDto, idText: String?, createdText: String?, health: List<String>, momId: Int?): Cow {
        val cow = Cow.create(
            number = item.number,
            number_mom = item.number_mom,
            gender = item.gender,
            image_url = item.image_url,
            user_id = item.user_id,
            comment = item.comment,
            latitude = item.latitude,
            longitude = item.longitude,
            location_updated_at = item.location_updated_at,
            last_seen_at = item.last_seen_at,
            cowType = item.cow_type,
            with_mom = item.with_mom,
            isMarkedTag = item.marked_tag
        )
        if (idText != null && idText.isDigitsOnly()) {
            cow.id = idText.toInt()
        }
        if (item.corpse != null) {
            cow.isCorpse = item.corpse
        }
        if (item.marked_tag != null) {
            cow.isMarkedTag = item.marked_tag
        }
        //the number of calvings is a field of a mother only
        if (cow is Mom) cow.num_of_calvings = item.num_of_calvings
        cow.created_at = com.israel.cowboyfriend.global.parseTimestampMillis(createdText)
        cow.mirroredHealthIssues = health
        cow.momId = momId
        return cow
    }

    //a cow from a row that came with a change from the server, or null when the row cannot be read
    private fun cowFromRecord(record: JsonObject): Cow? {
        val item = runCatching { rowJson.decodeFromJsonElement(CowDto.serializer(), record) }
            .onFailure { Log.w("Realtime", "a row of a cow was not read", it) }
            .getOrNull() ?: return null
        //the health problems are a json array of codes (as text when the column is sent as text)
        val health = when (val element = record["health_issues"]) {
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            is JsonPrimitive -> runCatching {
                (rowJson.parseToJsonElement(element.content) as JsonArray).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            }.getOrDefault(emptyList())
            else -> emptyList()
        }
        return buildCow(
            item,
            record["id"]?.jsonPrimitive?.contentOrNull,
            record["created_at"]?.jsonPrimitive?.contentOrNull,
            health,
            record["mom_id"]?.jsonPrimitive?.intOrNull
        ).also { CowExtras.fromRecord(record).applyTo(it) }
    }

    /**
     * a cow was added or changed on the server: it is put into the list of the cows, saved on the phone and shown at once. nothing
     * happens when a change waits on the phone to be sent (the phone is the truth, the server is read again after it was sent), when
     * the cow is not of this user, or when the list already shows the same cow (the echo of a save that this phone made itself)
     */
    private suspend fun onServerCowChanged(record: JsonObject) {
        val email = currentEmail() ?: return
        val owner = record["user_id"]?.jsonPrimitive?.contentOrNull
        if (!email.equals(owner, ignoreCase = true)) return
        val cow = cowFromRecord(record) ?: return
        val id = cow.id ?: return
        //an animal that left the herd (on another phone): it is taken out of the list like a deleted one
        if (cow.leftHerdAt != null) {
            onServerCowDeleted(id)
            return
        }

        var readAgain = false
        //what was done with the change, for the log (a change that is not applied is normal: most of them are the echo of a save of this phone)
        var outcome = "applied"
        pullMutex.withLock {
            if (db.pendingCount() > 0) { outcome = "ignored, a change waits to be sent"; return@withLock }
            val current = cowsDetails ?: run { outcome = "ignored, the list is not loaded"; return@withLock }
            val before = current.firstOrNull { it.id == id }
            val merged = CowListMerge.upsert(current, cow) ?: run { outcome = "ignored, the list shows it already"; return@withLock }
            val named = ArrayList(merged)
            nameTheMothers(named)
            db.saveCow(cow)
            cowsDetails = named
            _cowsDetails.postValue(named.toList())
            refreshLocalTourState()
            //a new calving of a mother: the last calving is in another table, so the list is read again
            readAgain = before != null && (before as? Mom)?.num_of_calvings != (cow as? Mom)?.num_of_calvings
        }
        Log.d("CowRealtime", "cow $id changed on the server: $outcome")
        if (readAgain) scheduleServerRead()
    }

    //a cow was deleted on the server: it is removed from the list and from the phone (when no change of it waits to be sent)
    private suspend fun onServerCowDeleted(id: Int) = pullMutex.withLock {
        if (db.pendingCount() > 0) return@withLock
        val current = cowsDetails ?: return@withLock
        val merged = CowListMerge.delete(current, id) ?: return@withLock
        val named = ArrayList(merged)
        nameTheMothers(named)
        db.deleteCow(id)
        cowsDetails = named
        _cowsDetails.postValue(named.toList())
        refreshLocalTourState()
    }

    /**
     * the channel of the changes was joined: the first time only when the list was not read a moment ago, after a break (no network,
     * the phone slept) always, because the changes of the break are not sent again by the server
     */
    private suspend fun onRealtimeJoined(afterReconnect: Boolean) {
        Log.d("CowRealtime", "the channel of the cows was joined (after a break: $afterReconnect)")
        if (!afterReconnect) {
            val lastRead = db.kvGet("last_pull")?.toLongOrNull() ?: 0L
            if (System.currentTimeMillis() - lastRead < RECENT_READ_MILLIS) return
        }
        refreshFromServer()
    }

    //the list is read from the server in a moment (many changes in a row are one read)
    private var serverReadJob: Job? = null
    private fun scheduleServerRead() {
        serverReadJob?.cancel()
        serverReadJob = viewModelScope.launch(Dispatchers.IO) {
            delay(SERVER_READ_DELAY_MILLIS)
            refreshFromServer()
        }
    }

//    /**
//     * insert to list of cows UI
//     */
//    fun insertToCowsListUI(cow: CowDto) {
//        cowsDetails?.add(
//            CowDetails(
//                number=cow.number, number_mom=cow.number_mom
//                ,gender=cow.gender, image_url=cow.image_url, user_id=cow.user_id, comment = cow.comment,latitude = cow.latitude, longitude = cow.longitude
//            )
//        )
//        _cowsDetails.value=cowsDetails?.toList()
//    }


}