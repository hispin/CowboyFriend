package com.israel.cowboyfriend.viewmodel

import android.util.Log
import androidx.lifecycle.MutableLiveData
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.classes.GroupUndo
import com.israel.cowboyfriend.classes.Place
import com.israel.cowboyfriend.offline.CowGroupLink
import com.israel.cowboyfriend.offline.CowPasture
import com.israel.cowboyfriend.offline.GroupSync
import com.israel.cowboyfriend.offline.LocalSummary
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SupabaseProvider
import com.israel.cowboyfriend.offline.allRows
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.ListSerializer
import org.json.JSONObject

/**
 * the groups of the animals (a part of the view model, in a file of its own). like every change they are saved on the phone at once (also without a
 * network) and wait in the outbox. [cows] is the list that is shown, [removeTreatment] takes a treatment back (for the undo) and [changed] publishes the
 * list again after a change
 */
class GroupsRepository(
    private val scope: CoroutineScope,
    private val cows: () -> List<Cow>?,
    private val removeTreatment: (String) -> Unit,
    private val changed: () -> Unit
) {

    private val db get() = OfflineHub.db

    /** the groups that are in use (the archived ones are not in it); the screens follow it */
    val groups = MutableLiveData<List<CowGroup>>()

    /** the last change of many animals or of a group that can be taken back, null when there is none; it stays while the app runs */
    val undo = MutableLiveData<GroupUndo?>()

    //every group that the phone knows, also the archived ones, as it is saved (the key "groups")
    private fun saved(): List<CowGroup> = db.kvGet(KEY)?.let { text ->
        runCatching { GroupSync.json.decodeFromString(ListSerializer(CowGroup.serializer()), text) }.getOrNull()
    }.orEmpty()

    private fun store(all: List<CowGroup>) {
        db.kvSet(KEY, GroupSync.json.encodeToString(ListSerializer(CowGroup.serializer()), all))
        groups.postValue(inUse(all))
    }

    private fun inUse(all: List<CowGroup>): List<CowGroup> = all.filter { !it.archived }.sortedBy { it.name }

    /** every group that the phone knows, also the removed ones (the history names them) */
    fun everyGroup(): List<CowGroup> = saved()

    /** the groups in use that are known now (read from the phone, so it is right also before they were published) */
    fun known(): List<CowGroup> = inUse(saved())

    /** the group with this id, or null (no group, an archived one, or one that was not read yet) */
    fun find(id: String?): CowGroup? = if (id == null) null else known().firstOrNull { it.id == id }

    /** shows the groups of the phone at once, and reads the table when there is a network; a group that waits to be sent stays as the phone has it */
    fun dbGetGroups() {
        groups.postValue(known())
        if (!OfflineHub.network.online.value) return
        scope.launch {
            runCatching {
                if (!SupabaseProvider.awaitLogin()) error("no login")
                SupabaseProvider.get().allRows<CowGroup>(GroupSync.TABLE)
            }
                .onSuccess { server ->
                    val waiting = db.ops(withFailed = true).filter { it.type == GroupSync.OP_SAVE }
                        .map { GroupSync.json.decodeFromString(CowGroup.serializer(), it.payload.getString("group")) }
                        .associateBy { it.id }
                    store(server.filter { it.id !in waiting } + waiting.values)
                }
                .onFailure { Log.w("Groups", "the groups were not read", it) }
        }
    }

    /**
     * saves [group] (a new one, or a changed one) and moves animals: [join] come into it and [leave] go out of it. when its area changed the animals
     * follow it, the ones that are apart only with [bringApart] (see [GroupRules.areaAfterGroupMove]). [label] says what was done, for the undo
     */
    fun save(group: CowGroup, join: List<Cow>, leave: List<Cow>, label: String, bringApart: Boolean = false) = recorded(label) { now ->
        val old = saved().firstOrNull { it.id == group.id }
        val moved = old?.pastureId != group.pastureId
        val written = group.copy(
            createdAt = old?.createdAt ?: LocalSummary.isoOf(now),
            pastureSince = if (moved) LocalSummary.isoOf(now) else old?.pastureSince
        )
        send(written)
        //the members that stay follow the area
        if (old != null && moved) {
            val staying = GroupRules.members(cows().orEmpty(), group.id).filter { member -> leave.none { it.id == member.id } }
            staying.forEach { setArea(it, GroupRules.areaAfterGroupMove(it.pastureId, old.pastureId, written.pastureId, bringApart)) }
        }
        //an animal that leaves stays where it was before this save
        leave.forEach { moveAnimal(it, old ?: written, null, now) }
        join.forEach { moveAnimal(it, find(it.groupId), written, now) }
    }

    /** moves all the animals of [from] into [to]; the ones that are apart stay where they are unless [bringApart]. [removeEmpty] archives [from] */
    fun merge(from: CowGroup, to: CowGroup, bringApart: Boolean, removeEmpty: Boolean, label: String) = recorded(label) { now ->
        GroupRules.members(cows().orEmpty(), from.id).forEach { cow ->
            put(cow, Place(to.id, GroupRules.areaAfterMerge(cow, from, to, bringApart)), now)
        }
        if (removeEmpty) send(from.copy(archived = true, archivedAt = LocalSummary.isoOf(now)))
    }

    /** removes a group: it is archived (the history keeps it), and its animals stay where they graze, without a group */
    fun archive(group: CowGroup, label: String) = recorded(label) { now ->
        GroupRules.members(cows().orEmpty(), group.id).forEach { moveAnimal(it, group, null, now) }
        send(group.copy(archived = true, archivedAt = LocalSummary.isoOf(now)))
    }

    /** moves one animal to the group [to] (null: out of any group); a move of one animal is not kept for the undo */
    fun move(cow: Cow, to: CowGroup?) {
        moveAnimal(cow, find(cow.groupId), to, System.currentTimeMillis())
        finish()
    }

    /** puts one animal in a group and in an area of its own (null: none); like [move] it is not kept for the undo */
    fun place(cow: Cow, groupId: String?, pastureId: String?) {
        put(cow, Place(groupId, pastureId), System.currentTimeMillis())
        finish()
    }

    /** marks and unmarks the replacement heifers (see Replacement): it moves nobody, so nothing is kept for the undo */
    fun setReplacement(join: List<Cow>, leave: List<Cow>) {
        join.forEach { mark(it, true) }
        leave.forEach { mark(it, false) }
        finish()
    }

    private fun mark(cow: Cow, candidate: Boolean) {
        cow.candidate = candidate
        com.israel.cowboyfriend.offline.CowCandidate.enqueue(db, cow) //before the cow is saved: it sends only what changed
        keep(cow)
    }

    /** takes the last change back (what was changed since stays); false when there is nothing to take back */
    fun undoLast(): Boolean {
        val action = undo.value ?: return false
        undo.value = null
        val now = System.currentTimeMillis()
        action.treatmentId?.let(removeTreatment)
        action.groupsToRestore(saved(), LocalSummary.isoOf(now)).forEach { send(it) }
        action.animalsToRestore { id -> cowOf(id)?.let { Place(it.groupId, it.pastureId) } }
            .forEach { change -> cowOf(change.id)?.let { put(it, change.before, now) } }
        finish()
        return true
    }

    //runs a change at one time, keeps what it did for the undo, and publishes the list
    private fun recorded(label: String, change: (now: Long) -> Unit) {
        val animals = places()
        val before = saved()
        change(System.currentTimeMillis())
        GroupUndo.of(label, animals, places(), before, saved())?.let { undo.value = it }
        finish()
    }

    private fun places(): Map<Int, Place> =
        cows().orEmpty().mapNotNull { cow -> cow.id?.let { it to Place(cow.groupId, cow.pastureId) } }.toMap()

    //the animal of the list with this id (also when it was added on the phone and has the id of the server by now)
    private fun cowOf(id: Int): Cow? {
        val list = cows().orEmpty()
        return list.firstOrNull { it.id == id } ?: db.resolveId(id)?.let { serverId -> list.firstOrNull { it.id == serverId } }
    }

    //the group on the phone and in the outbox
    private fun send(group: CowGroup) {
        store(saved().filter { it.id != group.id } + group)
        db.enqueue(GroupSync.OP_SAVE, JSONObject().put("group", GroupSync.json.encodeToString(CowGroup.serializer(), group)))
    }

    private fun moveAnimal(cow: Cow, from: CowGroup?, to: CowGroup?, at: Long) =
        put(cow, Place(to?.id, GroupRules.areaAfterMove(cow.pastureId, from, to)), at)

    //puts the animal in a group and an area: what differs is saved and waits to be sent
    private fun put(cow: Cow, place: Place, at: Long) {
        if (cow.groupId != place.groupId) {
            cow.groupId = place.groupId
            keep(cow)
            CowGroupLink.enqueue(db, cow, at)
        }
        setArea(cow, place.pastureId)
    }

    private fun setArea(cow: Cow, area: String?) {
        if (cow.pastureId == area) return
        cow.pastureId = area
        keep(cow)
        CowPasture.enqueue(db, cow)
    }

    private fun keep(cow: Cow) {
        cow.pendingSync = true
        db.saveCow(cow)
    }

    private fun finish() {
        changed()
        OfflineHub.requestSync()
    }

    private companion object {
        const val KEY = "groups"
    }
}
