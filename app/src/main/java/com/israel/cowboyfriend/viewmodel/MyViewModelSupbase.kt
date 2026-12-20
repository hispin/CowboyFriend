package com.israel.cowboyfriend.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.viewModelScope
import com.israel.cowboyfriend.DB.CowDto
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.classes.CowImageReplaceResult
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
import kotlinx.serialization.json.put
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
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
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.builtin.Email
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import com.israel.cowboyfriend.global.CowListMerge
import com.israel.cowboyfriend.offline.CowRealtime
import kotlinx.coroutines.delay
import io.github.jan.supabase.storage.storage
import com.israel.cowboyfriend.offline.CowJson
import com.israel.cowboyfriend.offline.LocalDb
import com.israel.cowboyfriend.offline.LocalSummary
import com.israel.cowboyfriend.offline.LocalTour
import com.israel.cowboyfriend.offline.LoginGuard
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.SyncStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import org.json.JSONArray
import java.io.File
import java.util.ArrayList
import java.util.UUID
import kotlin.runCatching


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

    //the parts that were split out of this class (see the review of the architecture): what the map shows (elements, pastures), the cattle tours, what is read
    //from the server about the cows, and the moving of the animals between the stages. the screens use [map] and [tours] directly
    val map = MapRepository(viewModelScope) { currentEmail() }
    val tours = ToursRepository(viewModelScope, { currentEmail() }, { cowsDetails })
    private val reader = CowServerReader()
    //the weighings and the groups of the animals
    val weighings = WeighingsRepository({ currentEmail() }, { cowsDetails }) { publishCows() }
    val groups = GroupsRepository(viewModelScope, { cowsDetails }, { id -> treatments = treatments.filter { it.id != id }; com.israel.cowboyfriend.offline.TreatmentRemoval.queue(db, id, treatments); linkTreatments() }) { publishCows() }
    //fixing and deleting an event or a treatment that is saved
    val records = RecordsRepository({ currentEmail() }, tours, { treatments }) { list -> treatments = list; linkTreatments(); publishCows() }
    private val stages = CowStageMover { cow, type -> dbUpdateCowDetails(cow, type) }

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
        //a while (it is refreshed when the network comes back) and the app must still work for the same user. the login screen is
        //shown only with a network and after the server refused the saved login, and nothing is deleted then (LoginGuard)
        val guard = LoginGuard(db::kvGet, db::kvSet) { needLogin.postValue(true) }
        viewModelScope.launch {
            supabase.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> status.session.user?.email?.let { onUserKnown(it); guard.loggedIn() }
                    is SessionStatus.NotAuthenticated -> guard.refused(status.isSignOut, OfflineHub.network.online.value)
                    else -> {}
                }
            }
        }
        viewModelScope.launch { OfflineHub.network.online.collect { if (it) guard.online() } }
        //the sync changed the data on the phone: the list is read from the phone again; when everything was sent the server is read
        viewModelScope.launch {
            OfflineHub.dataChanged.collect {
                withContext(Dispatchers.IO) { loadCowsFromLocal() }
                tours.refreshLocalState()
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
     * get user name; empty when no e-mail is saved (a fresh install), never the text "null"
     */
    fun getUserName(): String = currentEmail().orEmpty()


    /**
     * read the name of the farm of the user: of the farm for an owner and a coordinator, otherwise of the row of the user (see FarmData).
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
                com.israel.cowboyfriend.offline.FarmData.name(supabase, db, email)
            }.getOrNull()
            //a user without a row in the table has no farm name: nothing is published
            if (name != null) {
                _farmName.postValue(name)
                db.kvSet("farm_name", name)
            }
            callback(name ?: saved)
        }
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

    //the heat map of the map screen: the mode asked by the ranch dashboard (HEAT_OFF / HEAT_ALL / HEAT_ATTENTION), read by the
    //map screen when it is shown
    var pendingHeatMode = HEAT_OFF

    companion object {
        const val HEAT_OFF = 0
        const val HEAT_ALL = 1
        const val HEAT_ATTENTION = 2
        //a list that was read less than this ago is not read again when the channel of the changes is joined for the first time
        private const val RECENT_READ_MILLIS = 10_000L
        //the wait before the list is read again after a change that the row alone cannot show (a new calving)
        private const val SERVER_READ_DELAY_MILLIS = 1_500L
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
        if (stages.apply(cowsDetails)) cowsDetails?.let { MotherNames.apply(it) }
        _cowsDetails.postValue(cowsDetails?.toList())
        tours.refreshLocalState()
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
    fun dbGetCowsDetails(onDone: () -> Unit = {}) {
        if (cowsDetails.isNullOrEmpty()) loadCowsFromLocal()
        viewModelScope.launch(Dispatchers.IO) { refreshFromServer() }.invokeOnCompletion { onDone() }
    }

    //publishes the cows that are saved on the phone (nothing when the app was never online with this user)
    private fun loadCowsFromLocal() {
        //the treatments that were read the last time (they are not in the json of a cow)
        treatments = TreatmentJson.listFromText(db.kvGet("treatments"))
        //an animal that left the herd is not shown
        val saved = ArrayList(db.allCows().filter { it.leftHerdAt == null })
        if (saved.isEmpty()) return
        val sorted = ArrayList(MotherNames.sortByCalfNumber(saved) ?: saved)
        MotherNames.apply(sorted)
        cowsDetails = sorted
        linkTreatments(sorted)
        //the stages that the data says (a weaned calf, a heifer of 3 years, a pregnant heifer): only moves forward here, the events were not read in this run
        if (stages.apply(cowsDetails)) MotherNames.apply(sorted)
        _cowsDetails.postValue(sorted.toList())
        tours.refreshLocalState()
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
            //the rows of the table, turned into cows (see CowServerReader)
            //an owner and a coordinator get the whole herd of their farm: the farm and the role are read first (see FarmScope)
            val fresh = reader.fetchCows(email, com.israel.cowboyfriend.offline.FarmScope.refresh(supabase, db, email))

            //sort by calf number
            //the animals that left the herd (sold, given away) stay in the table but are not shown, so their mothers are not "calving" any more
            val inHerd = ArrayList(fresh.filter { it.leftHerdAt == null })
            val sorted = ArrayList(MotherNames.sortByCalfNumber(inHerd) ?: inHerd)
            MotherNames.apply(sorted)
            //how the last calving of every mother went (the table calvings may not exist yet: then nothing is shown)
            runCatching { reader.loadCalvings(sorted) }.onFailure {
                Log.w("Calvings", "the calvings were not read", it)
                //a read that failed (no network) must not wipe what the phone knows: the calvings of the last list stay
                CowServerReader.keepCalvingsFromPrevious(sorted, cowsDetails)
            }
            //the events and the treatments (the tables may not exist yet: then there are none, and the health problems of the cows work as before)
            var eventsRead = true
            runCatching { reader.loadEvents(sorted) }.onFailure {
                eventsRead = false
                Log.w("Events", "the events were not read", it)
                CowServerReader.keepEventsFromPrevious(sorted, cowsDetails)
            }
            runCatching { treatments = reader.loadTreatments() }.onFailure { Log.w("Events", "the treatments were not read", it) }
            //the weighings (the table may not exist yet: then the ones that the phone knows stay)
            runCatching { weighings.load(sorted) }.onFailure {
                Log.w("Weighings", "the weighings were not read", it)
                weighings.keepFromPrevious(sorted)
            }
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
                stages.eventsKnown = eventsRead
                if (stages.apply(cowsDetails)) MotherNames.apply(sorted)
                _cowsDetails.postValue(sorted.toList())
                true
            }
            if (!applied) {
                //a change of the phone came in while reading: it is read again a little later (the changes that wait are sent first)
                if (db.pendingCount() == 0) scheduleServerRead()
                return
            }
            db.kvSet("last_pull", System.currentTimeMillis().toString())
            tours.refreshLocalState()
            tours.adoptServerTour()
        } catch (e: CancellationException) {
            throw e
        } catch (ex: Exception) {
            Log.w("Offline", "the list of the cows was not read", ex)
        }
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
                //the number and the breed are sent only when they were changed in the window
                com.israel.cowboyfriend.offline.CowJson.putChanged(fields, cow, db.getCow(id))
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
            WEANED_TYPE -> fields.put("weaned_at", cow.weanedAt?.let { com.israel.cowboyfriend.offline.LocalSummary.isoOf(it) } ?: JSONObject.NULL)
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
        tours.recordEdit(cow, savedBefore)
        if (cow is Calf && cow.weanedAt == null && savedBefore?.weanedAt != null) fields.put("weaned_at", JSONObject.NULL) //a calf again: the server forgets the weaning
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
            val mom = MotherNames.momOf(cow, cowsDetails.orEmpty())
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
        if (type == LEFT_HERD_TYPE || type == WEANED_TYPE || type == LAST_SEEN_AT_TYPE || type == ALL_FIELDS_TYPE || type == CORPSE_TYPE) cowsDetails?.let { MotherNames.apply(it) }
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
            MotherNames.apply(list)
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
        //a pregnancy check also changes the pregnancy; those changes are sent first, so they arrive also when the server cannot take the check yet
        commitEventChange(cow, migrated + com.israel.cowboyfriend.classes.PregnancyChecks.effects(cow, event, now, currentEmail()) + event, before, becameCorpse, cowRepositoryCallback)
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

        tours.recordEdit(cow, before)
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
    fun dbAddTreatment(cow: Cow, treatment: Treatment, cowRepositoryCallback: CowRepositoryCB? = null, others: List<Cow> = emptyList()) {
        val id = cow.id
        if (id == null) {
            cowRepositoryCallback?.onRequestResult(0)
            return
        }
        treatment.id = UUID.randomUUID().toString()
        treatment.animalIds = listOf(id) + others.mapNotNull { it.id }
        treatment.recordedBy = currentEmail()
        treatment.recordedAt = System.currentTimeMillis()
        treatments = listOf(treatment) + treatments
        db.kvSet("treatments", TreatmentJson.listToText(treatments))
        //the card shows the mark of a waiting change until it is sent
        (others + cow).forEach { it.pendingSync = true; db.saveCow(it) }
        //a treatment of one animal goes with it when the animal is deleted; one of many names no single animal
        db.enqueue(SyncEngine.OP_TREATMENT_SAVE, JSONObject().apply { if (others.isEmpty()) put("cowId", id) }.put("treatment", TreatmentJson.toJson(treatment)))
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
        MotherNames.apply(cowsDetails!!)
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
        //the birth weight of a calf waits after the animal too
        weighings.queueNewAnimal(cow)
        publishCows()
        cowRepositoryCallback.onRequestResult(1)
        OfflineHub.requestSync()
    }

    /**
     * records a calving that gave no calf for the herd: a calf that was born dead, or an abortion ([outcome]). the calving is in the list of the mother
     * on the phone at once (on the day [at]) and waits in the outbox. a dead calf is counted in the number of calvings of the mother, an abortion is not. the pregnancy
     * that goes on ends with it (and a suspected abortion is decided, see [PregnancyEvents.endForCalving]). [callback] gets the number of calvings
     * of the cow after it, or null when the cow is not known
     */
    fun dbRecordCalvingWithoutCalf(cowId: Int, outcome: CalvingOutcome, difficulty: Int, at: Long = System.currentTimeMillis(), callback: (Int?) -> Unit) {
        //only a mother has calvings
        val cow = (cowsDetails?.firstOrNull { it.id == cowId } ?: db.getCow(cowId)) as? Mom
        if (cow == null) {
            callback(null)
            return
        }
        val before = db.getCow(cowId)
        val newCount = addCalvingWithoutCalf(cow, outcome, difficulty, at)
        //the pregnancy ends with the calving (nothing is changed when she was not pregnant)
        val ended = PregnancyEvents.endForCalving(cow, outcome, at)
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
        //an abortion is in the list but it is not a calving: it is not the last calving and not a hard one
        if (counted) { cow.lastCalvingAt = now; cow.lastCalvingDifficulty = difficulty; if (CalvingDifficulty.isHard(difficulty)) cow.hardCalvings++ }
        //a calf born dead and an abortion have no row in the herd: the calving is in the list of the mother without a calf
        cow.calvings = cow.calvings + Calving(
            motherId = cow.id, calvedAt = now, difficulty = difficulty, outcome = outcome,
            recordedBy = currentEmail(), recordedAt = System.currentTimeMillis()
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
        //the reason of a failure is told to the user (with the short text of the error) and written to the log, so it can be found
        if (cow == null) return callback(CowImageReplaceResult.noCow(cowId, cowsDetails?.size))
        val copy = CowImageFiles.copyFile(file, getApplication()).getOrElse { return callback(CowImageReplaceResult.copyFailed(it)) }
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

    /**
     * a cow was added or changed on the server: it is put into the list of the cows, saved on the phone and shown at once. nothing
     * happens when a change waits on the phone to be sent (the phone is the truth, the server is read again after it was sent), when
     * the cow is not in the herd that the user sees (see FarmScope), or when the list already shows the same cow (the echo of a save of this phone)
     */
    private suspend fun onServerCowChanged(record: JsonObject) {
        val email = currentEmail() ?: return
        if (!com.israel.cowboyfriend.offline.FarmScope.includes(db, record, email)) return
        val cow = reader.cowFromRecord(record) ?: return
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
            MotherNames.apply(named)
            db.saveCow(cow)
            cowsDetails = named
            _cowsDetails.postValue(named.toList())
            tours.refreshLocalState()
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
        MotherNames.apply(named)
        db.deleteCow(id)
        cowsDetails = named
        _cowsDetails.postValue(named.toList())
        tours.refreshLocalState()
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
}