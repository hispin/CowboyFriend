package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.EventStatus
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.offline.CalvingChangeSync
import com.israel.cowboyfriend.offline.LocalSummary
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.offline.SyncEngine
import com.israel.cowboyfriend.viewmodel.AnimalDetails
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import org.json.JSONArray
import org.json.JSONObject

/** How a screen remembers its lambing: by its id, and by its day while it was not sent yet and has none */
object LambingKey {
    private const val ARG_ID = "lambingId"
    private const val ARG_AT = "lambingAt"

    fun put(args: Bundle, calving: Calving) {
        args.putString(ARG_ID, calving.id)
        args.putLong(ARG_AT, calving.calvedAt)
    }

    fun find(args: Bundle, ewe: Mom?): Calving? {
        val id = args.getString(ARG_ID)
        return if (id != null) ewe?.calvings?.firstOrNull { it.id == id } else ewe?.calvings?.firstOrNull { it.calvedAt == args.getLong(ARG_AT) }
    }
}

/** What fixing or deleting a lambing changes in the ewe and in her lambs, without saving, so it is tested */
object LambingChange {

    //the moments that the server gives back may differ by less than a second
    private const val SAME_MOMENT = 1000L

    //a new pregnancy is not found by a check in the first two months after a lambing
    private const val FRESH_MILLIS = 60 * 86_400_000L

    /** the pregnancy that [calving] ended and the suspicion that it decided */
    fun endedBy(ewe: Mom, calving: Calving): List<Event> = ewe.events.filter { event ->
        (event is Pregnancy || event is SuspectedAbortion) && !event.isOpen() && calving.calvedAt > 0 &&
            event.closedAt?.let { Math.abs(it - calving.calvedAt) < SAME_MOMENT } == true
    }

    /**
     * what is open again without [calving] (nothing is changed here): the pregnancy that it ended and the suspicion that it decided. not when she is pregnant again,
     * lambed again after that pregnancy began, or was checked and found empty
     */
    fun toReopen(ewe: Mom, calving: Calving): List<Event> {
        val ended = endedBy(ewe, calving)
        val pregnancy = ended.filterIsInstance<Pregnancy>().firstOrNull() ?: return emptyList()
        val goesOn = PregnancyEvents.openPregnancy(ewe) == null &&
            ewe.calvings.none { it !== calving && it.calvedAt >= pregnancy.openedAt } &&
            ewe.events.none { it is PregnancyCheck && it.result == CheckResult.EMPTY && it.openedAt >= calving.calvedAt }
        return if (goesOn) listOf(pregnancy) + ended.filterIsInstance<SuspectedAbortion>() else emptyList()
    }

    fun reopen(events: List<Event>) = events.forEach {
        it.status = EventStatus.OPEN
        it.closedAt = null
        if (it is Pregnancy) it.endedByCalvingId = null
        if (it is SuspectedAbortion) {
            it.confirmed = null
            it.calvingId = null
        }
    }

    /** the lambs whose birth date is the day of the lambing (or is not known): it moves with it. a date that was fixed to another day stays */
    fun bornThen(calving: Calving, flock: List<Cow>): List<Cow> = flock.filter { lamb ->
        lamb.id in calving.calfIds && lamb.created_at.let { it == null || (calving.calvedAt > 0 && Math.abs(it - calving.calvedAt) < Calving.SAME_CALVING_MILLIS) }
    }

    /** true when she has another lambing on this day: one day is one lambing */
    fun isTaken(ewe: Mom, calving: Calving, at: Long): Boolean =
        ewe.calvings.any { it !== calving && it.calvedAt > 0 && Math.abs(it.calvedAt - at) < Calving.SAME_CALVING_MILLIS }

    /** the columns of the table that are different in [fixed] */
    fun fields(saved: Calving, fixed: Calving): JSONObject = JSONObject().apply {
        if (fixed.calvedAt != saved.calvedAt) put("calved_at", LocalSummary.isoOf(fixed.calvedAt))
        if (fixed.difficulty != saved.difficulty) put("difficulty", fixed.difficulty)
        if (fixed.litterSize != saved.litterSize) put("litter_size", fixed.litterSize)
        if (fixed.notes.orEmpty() != saved.notes.orEmpty()) put("notes", fixed.notes ?: JSONObject.NULL)
        if (fixed.milkScore != saved.milkScore) put("milk_score", fixed.milkScore ?: JSONObject.NULL)
        if (fixed.latitude != saved.latitude || fixed.longitude != saved.longitude) {
            put("latitude", fixed.latitude ?: JSONObject.NULL)
            put("longitude", fixed.longitude ?: JSONObject.NULL)
        }
    }

    /**
     * a pregnancy from before there were events is only the mark "pregnant" of the old column of problems, and a lambing closes events: it takes the mark off too.
     * gives back true when there was one
     */
    fun endOldMark(ewe: Mom): Boolean {
        if (PregnancyEvents.openPregnancy(ewe) != null || HealthEvents.PREGNANT !in ewe.mirroredHealthIssues) return false
        ewe.mirroredHealthIssues = ewe.mirroredHealthIssues - HealthEvents.PREGNANT
        return true
    }

    /** true for her last lambing when it is so close that a mark "pregnant" can only be of the pregnancy that it ended */
    fun isFresh(ewe: Mom, calving: Calving, now: Long): Boolean =
        calving.outcome != CalvingOutcome.ABORTED && calving === ewe.lastCalving() && now - calving.calvedAt < FRESH_MILLIS

    /** her last lambing and how many were hard, worked out again from the list */
    fun refreshLast(ewe: Mom) {
        val last = ewe.lastCalving()?.takeIf { it.calvedAt > 0 }
        ewe.lastCalvingAt = last?.calvedAt
        ewe.lastCalvingDifficulty = last?.difficulty
        ewe.hardCalvings = ewe.hardCalvingsInList()
    }
}

/** Saves a lambing that was fixed, and deletes one: on the phone at once and in the outbox */
class LambingRecords(private val model: MyViewModelSupbase) {

    private val db get() = OfflineHub.db
    private val flock get() = model.cowsDetails.orEmpty()

    /** [fixed] takes the place of [saved]. another day moves the birth of its lambs, their birth weight, and the end of the pregnancy */
    fun save(ewe: Mom, saved: Calving, fixed: Calving): Boolean {
        val id = ewe.id ?: return false
        //a ewe that lambed before the fix of the old mark: saving her lambing again is enough
        if (LambingChange.isFresh(ewe, saved, System.currentTimeMillis())) endOldMark(ewe)
        val fields = LambingChange.fields(saved, fixed)
        if (fields.length() == 0) return true
        val moved = fixed.calvedAt != saved.calvedAt
        val events = if (moved) LambingChange.endedBy(ewe, saved) else emptyList()
        val lambs = if (moved) LambingChange.bornThen(saved, flock) else emptyList()
        events.forEach { it.closedAt = fixed.calvedAt }
        ewe.calvings = ewe.calvings.map { if (it === saved) fixed else it }
        CalvingChangeSync.queueEdit(db, id, saved, fixed.calvedAt, fields)
        for (lamb in lambs) {
            model.records.saveDetails(lamb, AnimalDetails.of(lamb).copy(bornAt = fixed.calvedAt), flock)
            lamb.weighings.filter { it.kind == WeighingKind.BIRTH }.forEach { model.weighings.update(lamb.id ?: 0, it, it.weightKg, fixed.calvedAt, WeighingKind.BIRTH) }
        }
        finish(ewe, events)
        return true
    }

    /** takes [calving] off [ewe]: one lambing less, and the pregnancy that it ended goes on. the [lambs] are deleted too; the others stay in the flock, hers */
    fun delete(ewe: Mom, calving: Calving, lambs: List<Cow>): Boolean {
        val id = ewe.id ?: return false
        val events = LambingChange.toReopen(ewe, calving)
        LambingChange.reopen(events)
        ewe.calvings = ewe.calvings.filter { it !== calving }
        CalvingChangeSync.queueDelete(db, id, calving)
        //an abortion was never counted
        val count = ewe.num_of_calvings ?: 0
        if (calving.outcome != CalvingOutcome.ABORTED && count > 0) {
            ewe.num_of_calvings = count - 1
            db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", id).put("fields", JSONObject().put("num_of_calvings", count - 1)))
        }
        lambs.forEach { model.dbDeleteCow(it) }
        finish(ewe, events)
        return true
    }

    /** the lambing ends a pregnancy that is only a mark of the old column (see [LambingChange.endOldMark]) */
    fun endOldMark(ewe: Mom) {
        if (!LambingChange.endOldMark(ewe)) return
        db.enqueue(SyncEngine.OP_COW_UPDATE, JSONObject().put("cowId", ewe.id).put("fields", JSONObject().put("health_issues", JSONArray(ewe.mirroredHealthIssues))))
        finish(ewe, emptyList())
    }

    //the ewe is saved with her events, and every screen draws again
    private fun finish(ewe: Mom, events: List<Event>) {
        LambingChange.refreshLast(ewe)
        ewe.pendingSync = true
        if (events.isNotEmpty()) {
            model.records.saveEvent(ewe, events.first(), events.drop(1))
        } else {
            model.tours.recordEdit(ewe, ewe.id?.let { db.getCow(it) })
            db.saveCow(ewe)
            model._cowsDetails.value = model.cowsDetails?.toList()
            OfflineHub.requestSync()
        }
        model.tours.dbLoadTourState()
    }
}
