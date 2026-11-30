package com.israel.cowboyfriend.viewmodel

import android.util.Log
import androidx.lifecycle.MutableLiveData
import com.israel.cowboyfriend.classes.MapChange
import com.israel.cowboyfriend.classes.MapElement
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.offline.FarmData
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.allRows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.json.JSONObject

/**
 * what the map screen shows besides the cows (it was inside the view model): the elements the user added (gate, bones, pen) and the grazing areas
 * (pastures). both are kept on the phone, shown at once, and sent through the outbox like every change; the server is read only when there is a
 * network and no change of the same kind waits to be sent. [email] is the e-mail of the logged in user
 */
class MapRepository(
    private val scope: CoroutineScope,
    private val email: () -> String?
) {

    private val db get() = OfflineHub.db
    private val supabase get() = SupabaseProvider.get()

    //the elements added to the map, of the farm or of the user (see FarmData); the map screen follows it
    val mapElements = MutableLiveData<List<MapElement>>()

    //the grazing areas of the ranch; the map screen follows it. kept on the phone (the key "pastures") and in the table pastures (supabase/pastures.sql)
    val pastures = MutableLiveData<List<Pasture>>()

    /**
     * loads the map elements of the user and publishes them in [mapElements]; a failure is only logged
     * (the map is still usable without the elements)
     */
    fun dbGetMapElements() {
        val email = email() ?: return
        //the elements that are saved on the phone are shown at once
        savedMapElements()?.let { mapElements.postValue(it) }
        //the list of the server replaces them only when no change of the elements waits to be sent
        if (!OfflineHub.network.online.value || db.ops().any { it.type == SyncEngine.OP_MAP_ELEMENTS }) return
        scope.launch {
            runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                //the ones of the farm for an owner and a coordinator, otherwise the ones of the user
                FarmData.mapElements(supabase, db, email)
            }
                .onSuccess {
                    if (db.ops().none { op -> op.type == SyncEngine.OP_MAP_ELEMENTS }) {
                        db.kvSet("map_elements", Json.encodeToString(it))
                        db.kvSet("map_elements_loaded", "1")
                        mapElements.postValue(it)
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
     * replaces a waiting one, and carries what that one changed). [callback] gets true when the new list was saved on the phone
     */
    fun dbChangeMapElements(change: (List<MapElement>) -> List<MapElement>, callback: (Boolean) -> Unit) {
        val email = email()
        if (email == null) {
            callback(false)
            return
        }
        val before = mapElements.value ?: savedMapElements().orEmpty()
        val updated = change(before)
        val text = Json.encodeToString(updated)
        db.kvSet("map_elements", text)
        mapElements.postValue(updated)
        //what was changed, together with the changes that still wait (a list that the farm shares gets only these, see FarmData)
        val waiting = db.ops(withFailed = true).lastOrNull { it.type == SyncEngine.OP_MAP_ELEMENTS }?.let { FarmData.changeOf(it.payload) }
        val now = MapChange.between(before, updated)
        db.deleteOpsOfType(SyncEngine.OP_MAP_ELEMENTS)
        //"merge": the list of the server was never read on this phone, so the sync adds the elements that the server holds
        val payload = JSONObject().put("email", email).put("elements", text).put("merge", db.kvGet("map_elements_loaded") == null)
        FarmData.putChange(payload, waiting?.then(now) ?: now)
        db.enqueue(SyncEngine.OP_MAP_ELEMENTS, payload)
        callback(true)
        OfflineHub.requestSync()
    }

    // ----- the grazing areas (pastures) drawn on the map -----

    //the areas that were saved on the phone (null when they were never saved)
    private fun savedPastures(): List<Pasture>? =
        db.kvGet("pastures")?.let { runCatching { Json.decodeFromString<List<Pasture>>(it) }.getOrNull() }

    /** the areas that are known now: the ones that were published, or the ones that are saved on the phone */
    fun knownPastures(): List<Pasture> = pastures.value ?: savedPastures().orEmpty()

    /**
     * shows the areas that are on the phone at once, and reads the list of the server when there is a network and no change of the areas waits to be
     * sent (the table may not exist yet: the areas of the phone stay). a failure is only logged
     */
    fun dbGetPastures() {
        savedPastures()?.let { pastures.postValue(it) }
        if (!OfflineHub.network.online.value || pastureChangeWaits()) return
        scope.launch {
            runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                supabase.allRows<Pasture>("pastures")
            }
                .onSuccess { list ->
                    //a change that was made while the list was read wins: the list of the server is not used then
                    if (!pastureChangeWaits()) {
                        val shown = list.filter { !it.archived }
                        db.kvSet("pastures", Json.encodeToString(shown))
                        pastures.postValue(shown)
                    }
                }
                .onFailure { Log.w("Pastures", "the pastures were not read", it) }
        }
    }

    //true when a save or a delete of an area waits in the outbox
    private fun pastureChangeWaits(): Boolean = db.ops().any { it.type == SyncEngine.OP_PASTURE_SAVE || it.type == SyncEngine.OP_PASTURE_DELETE }

    /**
     * adds an area or replaces the one with the same id: saved on the phone and shown at once, and it waits in the outbox to be sent. [callback] gets true
     * when it was saved on the phone
     */
    fun dbSavePasture(pasture: Pasture, callback: (Boolean) -> Unit) {
        val list = pastures.value ?: savedPastures().orEmpty()
        val updated = if (list.any { it.id == pasture.id }) list.map { if (it.id == pasture.id) pasture else it } else list + pasture
        db.kvSet("pastures", Json.encodeToString(updated))
        pastures.postValue(updated)
        db.enqueue(SyncEngine.OP_PASTURE_SAVE, JSONObject().put("pasture", Json.encodeToString(pasture)))
        callback(true)
        OfflineHub.requestSync()
    }

    //deletes an area: gone from the phone and from the screen at once, and the deletion waits in the outbox to be sent
    fun dbDeletePasture(id: String, callback: (Boolean) -> Unit) {
        val updated = (pastures.value ?: savedPastures().orEmpty()).filter { it.id != id }
        db.kvSet("pastures", Json.encodeToString(updated))
        pastures.postValue(updated)
        db.enqueue(SyncEngine.OP_PASTURE_DELETE, JSONObject().put("id", id))
        callback(true)
        OfflineHub.requestSync()
    }
}
