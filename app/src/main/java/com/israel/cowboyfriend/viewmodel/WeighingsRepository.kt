package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.DB.WeighingRowDto
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.WeighingJson
import com.israel.cowboyfriend.offline.WeighingSync
import com.israel.cowboyfriend.offline.allRows
import org.json.JSONObject
import java.util.UUID

/**
 * the weighings of the animals (a part of the view model, in a file of its own): adding and deleting a weighing, and reading them from the server.
 * like every change it is saved on the phone at once (also without a network) and waits in the outbox. [email] is the user, [cows] the list that is
 * shown, and [changed] publishes that list again after a change
 */
class WeighingsRepository(
    private val email: () -> String?,
    private val cows: () -> List<Cow>?,
    private val changed: () -> Unit
) {

    private val db get() = OfflineHub.db

    /** the animal of the list with the id [cowId] (also when it was added on the phone and has the id of the server by now) */
    fun cowOf(cowId: Int): Cow? {
        val list = cows() ?: return null
        return list.firstOrNull { it.id == cowId } ?: db.resolveId(cowId)?.let { serverId -> list.firstOrNull { it.id == serverId } }
    }

    /** a new weighing of the animal [cowId]; false when the animal is not in the list */
    fun add(cowId: Int, weightKg: Double, weighedAt: Long, kind: WeighingKind): Boolean {
        val cow = cowOf(cowId) ?: return false
        val weighing = Weighing(weighedAt = weighedAt, weightKg = weightKg, kind = kind)
        cow.weighings = Weighings.newestFirst(cow.weighings + weighing)
        queue(cow, listOf(weighing))
        changed()
        OfflineHub.requestSync()
        return true
    }

    /** fixes [weighing] of the animal [cowId]: the weight, the day and why. it keeps its id, so the same row of the table is written again */
    fun update(cowId: Int, weighing: Weighing, weightKg: Double, weighedAt: Long, kind: WeighingKind): Boolean {
        val cow = cowOf(cowId) ?: return false
        val id = weighing.id ?: return false
        val fixed = weighing.copy(weightKg = weightKg, weighedAt = weighedAt, kind = kind)
        cow.weighings = Weighings.newestFirst(cow.weighings.map { if (it.id == id) fixed else it })
        dropWaiting(id)
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(WeighingSync.OP_SAVE, JSONObject().put("cowId", cow.id).put("weighing", WeighingJson.toJson(fixed)))
        changed()
        OfflineHub.requestSync()
        return true
    }

    //a save of the weighing [id] that still waits (or gave up) is not sent any more
    private fun dropWaiting(id: String) = db.ops(withFailed = true)
        .filter { it.type == WeighingSync.OP_SAVE && it.payload.optJSONObject("weighing")?.optString("id") == id }
        .forEach { db.deleteOp(it.seq) }

    /** takes [weighing] off the animal [cowId] (a wrong number): from the phone at once, and from the table when it is sent */
    fun delete(cowId: Int, weighing: Weighing): Boolean {
        val cow = cowOf(cowId) ?: return false
        val id = weighing.id ?: return false
        cow.weighings = cow.weighings.filter { it.id != id }
        dropWaiting(id)
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(WeighingSync.OP_DELETE, JSONObject().put("cowId", cow.id).put("weighingId", id))
        changed()
        OfflineHub.requestSync()
        return true
    }

    /**
     * the weighings that a new animal starts with (the birth weight of a calf): it is called after the animal itself was put in the outbox, so they
     * are sent after it. the caller publishes the list and asks for the sync
     */
    fun queueNewAnimal(cow: Cow) {
        if (cow.weighings.isNotEmpty()) queue(cow, cow.weighings)
    }

    //gives every weighing its id, its animal and who recorded it, saves the cow on the phone and puts the weighings in the outbox
    private fun queue(cow: Cow, added: List<Weighing>) {
        val now = System.currentTimeMillis()
        for (weighing in added) {
            weighing.id = UUID.randomUUID().toString()
            weighing.animalId = cow.id
            weighing.recordedBy = email()
            weighing.recordedAt = now
        }
        cow.pendingSync = true
        db.saveCow(cow)
        for (weighing in added) {
            db.enqueue(WeighingSync.OP_SAVE, JSONObject().put("cowId", cow.id).put("weighing", WeighingJson.toJson(weighing)))
        }
    }

    /**
     * reads the weighings of the ranch (the table weighings) and gives every animal of [fresh] its own, the latest first. they are read in pages
     * (see ServerPages). the changes that were not sent (also the ones that gave up) are kept
     */
    suspend fun load(fresh: List<Cow>) {
        val rows = SupabaseProvider.get().allRows<WeighingRowDto>(WeighingSync.TABLE)

        val ops = db.ops(withFailed = true)
        val waiting = ops.filter { it.type == WeighingSync.OP_SAVE }.mapNotNull { op ->
            op.payload.optJSONObject("weighing")?.let { WeighingJson.fromJson(it) }
        }.onEach { weighing -> weighing.animalId = weighing.animalId?.let { db.resolveId(it) ?: it } }
        val deleted = ops.filter { it.type == WeighingSync.OP_DELETE }.map { it.payload.optString("weighingId") }.toSet()

        val byAnimal = Weighings.merge(rows.map { it.toWeighing() }, waiting, deleted).groupBy { it.animalId }
        for (cow in fresh) cow.weighings = Weighings.newestFirst(byAnimal[cow.id].orEmpty())
    }

    /** a read that failed (no network, or the table does not exist yet) must not wipe what the phone knows: the weighings of the last list stay */
    fun keepFromPrevious(fresh: List<Cow>) {
        val previous = cows()?.associateBy { it.id } ?: return
        for (cow in fresh) previous[cow.id]?.let { cow.weighings = it.weighings }
    }
}
