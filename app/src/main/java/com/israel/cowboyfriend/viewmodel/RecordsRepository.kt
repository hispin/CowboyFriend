package com.israel.cowboyfriend.viewmodel

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyCheckUndo
import com.israel.cowboyfriend.classes.PregnancyChecks
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.offline.EventJson
import com.israel.cowboyfriend.offline.EventRemoval
import com.israel.cowboyfriend.offline.FarmScope
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.offline.TreatmentJson
import com.israel.cowboyfriend.offline.TreatmentRemoval
import org.json.JSONArray
import org.json.JSONObject

/**
 * Fixing the basic details of an animal, and fixing and deleting an event or a treatment that is saved already (a part of the view model, in a file of its own). like every change it is saved on the
 * phone at once and waits in the outbox. [treatments] are the treatments of the ranch, and [publish] takes their new list and shows the animals again
 */
class RecordsRepository(
    private val email: () -> String?,
    private val tours: ToursRepository,
    private val treatments: () -> List<Treatment>,
    private val publish: (List<Treatment>) -> Unit
) {

    private val db get() = OfflineHub.db

    /** the server lets only an owner and a coordinator delete an event or a treatment. a role that is not known yet is not refused here: the server decides */
    fun canDelete(): Boolean = FarmScope.saved(db)?.seesWholeHerd != false

    // ----- the basic details -----

    /**
     * the [details] of [cow] were fixed: what changed is saved and sent. [flock] is the list that is shown: the lambs that know their mother only by her number get
     * the new one, so they stay hers
     */
    fun saveDetails(cow: Cow, details: AnimalDetails, flock: List<Cow>): Boolean {
        val id = cow.id ?: return false
        val before = db.getCow(id)
        val old = cow.number
        val lambs = if (old == null || details.number == null || details.number == old) emptyList()
        else flock.filter { it.number_mom == old && MotherNames.momOf(it, flock) === cow }
        val fields = details.applyTo(cow, System.currentTimeMillis())
        if (fields.length() == 0) return true
        tours.recordEdit(cow, before)
        update(cow, fields)
        for (lamb in lambs) {
            lamb.number_mom = cow.number
            update(lamb, JSONObject().put("number_mom", cow.number))
        }
        //the names of the mothers are worked out from the numbers and the birth dates
        MotherNames.apply(flock)
        publish(treatments())
        OfflineHub.requestSync()
        return true
    }

    private fun update(cow: Cow, fields: JSONObject) {
        cow.pendingSync = true
        db.saveCow(cow)
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", cow.id).put("fields", fields))
    }

    // ----- events -----

    /** [event] of [cow] was changed in place: it is saved again as a whole. [alsoChanged] and [removed] are other events that changed because of it */
    fun saveEvent(cow: Cow, event: Event, alsoChanged: List<Event> = emptyList(), removed: List<Event> = emptyList()): Boolean =
        commit(cow, (alsoChanged + event).distinct(), removed)

    /** the day, the result and the text of a pregnancy check are fixed: what the old result did to the pregnancy is taken back, and the new one does its part */
    fun saveCheck(cow: Cow, check: PregnancyCheck, fixed: PregnancyCheck): Boolean {
        val same = check.result == fixed.result && check.openedAt == fixed.openedAt
        val undone = if (same) PregnancyCheckUndo.Result() else PregnancyCheckUndo.undo(cow, check)
        cow.events = cow.events.filter { it !in undone.removed }
        check.result = fixed.result
        check.openedAt = fixed.openedAt
        check.closedAt = fixed.openedAt
        check.description = fixed.description
        val effects = if (same) emptyList() else PregnancyChecks.effects(cow, check, System.currentTimeMillis(), email())
        return saveEvent(cow, check, undone.changed + effects, undone.removed)
    }

    /** [event] is deleted. a check takes back what it changed about the pregnancy, and without its death the animal is alive again */
    fun deleteEvent(cow: Cow, event: Event): Boolean {
        val undone = if (event is PregnancyCheck) PregnancyCheckUndo.undo(cow, event) else PregnancyCheckUndo.Result()
        return commit(cow, undone.changed, undone.removed + event)
    }

    //the animal and its events are saved on the phone and queued in the order they are sent: the columns of the animal, the events, and what was deleted
    private fun commit(cow: Cow, changed: List<Event>, removed: List<Event>): Boolean {
        val id = cow.id ?: return false
        val before = db.getCow(id)
        cow.events = cow.events.filter { it !in removed }.sortedByDescending { it.openedAt }
        val fields = JSONObject()
        if (cow.isCorpse && removed.any { it is Death } && cow.events.none { it is Death }) {
            cow.isCorpse = false
            fields.put("corpse", false)
        }
        //the column health_issues is a copy of the open problems
        val codes = HealthEvents.codesOf(cow.events)
        if ((changed + removed).any { it is MedicalProblem || it is Pregnancy } && codes != cow.mirroredHealthIssues) {
            cow.mirroredHealthIssues = codes
            fields.put("health_issues", JSONArray(codes))
        }
        tours.recordEdit(cow, before)
        cow.pendingSync = true
        db.saveCow(cow)
        if (fields.length() > 0) db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", fields))
        for (event in changed) {
            event.id?.let { EventRemoval.dropWaiting(db, it) }
            db.enqueue(SyncEngine.OP_EVENT_SAVE, JSONObject().put("cowId", id).put("event", EventJson.toJson(event)))
        }
        removed.mapNotNull { it.id }.forEach { EventRemoval.queue(db, id, it) }
        publish(treatments())
        OfflineHub.requestSync()
        return true
    }

    // ----- treatments -----

    /** [treatment] (a changed copy, with the same id) takes the place of the one that is saved, for all the animals that got it */
    fun saveTreatment(treatment: Treatment): Boolean {
        val id = treatment.id ?: return false
        if (treatments().none { it.id == id }) return false
        val all = treatments().map { if (it.id == id) treatment else it }
        db.kvSet("treatments", TreatmentJson.listToText(all))
        //an older save of it that still waits (or gave up) is not sent any more
        db.ops(withFailed = true)
            .filter { it.type == SyncEngine.OP_TREATMENT_SAVE && it.payload.optJSONObject("treatment")?.optString("id") == id }
            .forEach { db.deleteOp(it.seq) }
        val payload = JSONObject().put("treatment", TreatmentJson.toJson(treatment))
        treatment.animalIds.singleOrNull()?.let { payload.put("cowId", it) }
        db.enqueue(SyncEngine.OP_TREATMENT_SAVE, payload)
        publish(all)
        OfflineHub.requestSync()
        return true
    }

    /** takes [cow] out of [treatment], which stays for the other animals that got it */
    fun removeFromTreatment(cow: Cow, treatment: Treatment): Boolean {
        val events = cow.events.mapNotNull { it.id }.toSet()
        //an id that only the phone knew is the id of the server by now
        val others = treatment.animalIds.filter { it != cow.id && db.resolveId(it) != cow.id }
        if (others.isEmpty()) return deleteTreatment(treatment)
        return saveTreatment(treatment.copy(animalIds = others, eventIds = treatment.eventIds.filter { it !in events }))
    }

    /** deletes [treatment] for all the animals that got it */
    fun deleteTreatment(treatment: Treatment): Boolean {
        val id = treatment.id ?: return false
        val rest = treatments().filter { it.id != id }
        TreatmentRemoval.queue(db, id, rest)
        publish(rest)
        OfflineHub.requestSync()
        return true
    }
}
