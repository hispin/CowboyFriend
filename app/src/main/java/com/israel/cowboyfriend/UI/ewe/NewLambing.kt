package com.israel.cowboyfriend.UI.ewe

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.LAST_SEEN_AT_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.offline.CalvingChangeSync
import com.israel.cowboyfriend.offline.CalvingDetailsSync
import com.israel.cowboyfriend.offline.CowGroupLink
import com.israel.cowboyfriend.offline.CowPasture
import com.israel.cowboyfriend.offline.LocalDb
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.util.Calendar
import com.israel.cowboyfriend.species.Species

/** one lamb as it was entered; [sex] is a position of CowLabels (0 male, 1 female) or null, [number] and [weight] are the typed texts */
data class LambEntry(val number: String = "", val sex: Int? = null, val weight: String = "", val dead: Boolean = false) {
    //a dead lamb gets no number
    val numberValue: Int? get() = if (dead) null else number.trim().toIntOrNull()?.takeIf { it > 0 }
    val weightValue: Double? get() = Weighings.parseKg(weight)
}

/** A new lambing as it was entered in the screen ([LambingDialogFragment]): the check of it, and the lambs that it gives. without the screen, so it is tested */
data class NewLambing(
    val at: Long, val difficulty: Int, val lambs: List<LambEntry>, val note: String,
    //where it was (latitude, longitude), null when it is not known
    val place: Pair<Double, Double>? = null,
    //the milk of the ewe, 1 to 5, null when it was not entered
    val milk: Int? = null
) {

    enum class Problem { SEX_MISSING, WEIGHT_WRONG, NUMBER_TWICE }

    val allDead: Boolean get() = lambs.all { it.dead }

    /** the first thing that has to be fixed and the place of its lamb, or null when it can be saved. a number and a weight are not a must */
    fun problem(): Pair<Int, Problem>? {
        lambs.forEachIndexed { index, lamb ->
            //of a dead lamb the sex may be unknown
            if (!lamb.dead && lamb.sex == null) return index to Problem.SEX_MISSING
            if (lamb.weight.isNotBlank() && (lamb.weightValue ?: Double.MAX_VALUE) > MAX_BIRTH_KG) return index to Problem.WEIGHT_WRONG
            if (lamb.numberValue != null && lambs.take(index).any { it.numberValue == lamb.numberValue }) return index to Problem.NUMBER_TWICE
        }
        return null
    }

    /**
     * when the ewe and her lambs were seen: a lambing of today is written next to them, so it is [now]; one of another day may be written at home, so it is the
     * time of the lambing
     */
    fun seenAt(now: Long): Long = if (dayOf(at) == dayOf(now)) now else at

    private fun dayOf(millis: Long): Int =
        Calendar.getInstance().apply { timeInMillis = millis }.let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    /**
     * the lambs as animals of the flock, the living first. all of them have the time of the lambing, so they are one lambing (see Mom.addCalving). a lamb that
     * was born dead next to a living one is a dead animal of the flock, as the model says (see CalvingOutcome.ALIVE)
     */
    fun animals(ewe: Mom, email: String?, now: Long): List<Cow> = lambs.sortedBy { it.dead }.map { lamb ->
        val seen = seenAt(now)
        Cow.create(
            number = lamb.numberValue, number_mom = ewe.number, gender = lamb.sex?.let { CowLabels.storedGenderFromSpinner(it + 1) },
            image_url = null, user_id = email, comment = null, latitude = null, longitude = null, location_updated_at = null, last_seen_at = seen,
            cowType = CowLabels.storedType(CowLabels.TYPE_CALF), with_mom = if (lamb.dead) null else seen, isMarkedTag = false
        ).also { animal ->
            animal.created_at = at
            animal.isCorpse = lamb.dead
            animal.momId = ewe.id
            //a lamb is born in the group and in the grazing area of its mother
            animal.groupId = ewe.groupId
            animal.pastureId = ewe.pastureId
            (animal as? Calf)?.calvingDifficulty = difficulty
            lamb.weightValue?.let { animal.weighings = listOf(Weighing(weighedAt = at, weightKg = it, kind = WeighingKind.BIRTH)) }
        }
    }

    companion object {
        const val MAX_LAMBS = 4

        //a heavier lamb is a decimal point that was not typed (42 and not 4.2)
        const val MAX_BIRTH_KG = Species.MAX_BIRTH_KG
    }
}

/** Saves a new lambing: on the phone at once (the card shows it) and in the outbox. it uses the saving of the app, so twins are one lambing and a pregnancy ends */
object LambingSaver {

    /**
     * [deadLambs] describes the lambs of a lambing without a living lamb ("M 3.5, F"): they are not animals of the flock, so what was entered is kept in the
     * note. false when nothing was saved (the ewe is not in the list any more)
     */
    fun save(model: MyViewModelSupbase, eweId: Int, lambing: NewLambing, deadLambs: String): Boolean {
        val ewe = eweOf(model, eweId) ?: return false
        val db = OfflineHub.db
        val now = System.currentTimeMillis()
        var saved = true
        if (lambing.allDead) {
            model.dbRecordCalvingWithoutCalf(eweId, CalvingOutcome.DEAD, lambing.difficulty, lambing.at) { saved = it != null }
        } else {
            for (animal in lambing.animals(ewe, model.currentEmail(), now)) {
                model.dbInsertCowDetails(animal, object : CowRepositoryCB {
                    override fun onRequestResult(result: Int) {
                        if (result != 1) saved = false
                    }
                })
                //the grazing area and the group are changes of their own, sent after the animal
                if (animal.pastureId != null) CowPasture.enqueue(db, animal)
                if (animal.groupId != null) CowGroupLink.enqueue(db, animal)
            }
        }
        if (!saved) return false

        //the note, the place, and how many were born dead: the ewe is read again, because a lambing may move her to another stage
        val mother = eweOf(model, eweId) ?: return true
        LambingRecords(model).endOldMark(mother)
        markSeen(model, mother, lambing.seenAt(now), now)
        val outcome = if (lambing.allDead) CalvingOutcome.DEAD else CalvingOutcome.ALIVE
        val calving = mother.calvings.filter { it.outcome == outcome && Math.abs(it.calvedAt - lambing.at) < Calving.SAME_CALVING_MILLIS }
            .minByOrNull { Math.abs(it.calvedAt - lambing.at) } ?: return true
        val note = listOf(calving.notes.orEmpty(), lambing.note, if (lambing.allDead) deadLambs else "")
            .map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" · ")
        val litter = if (lambing.allDead) lambing.lambs.size else maxOf(calving.litterSize, calving.calfIds.size)
        if (note != calving.notes.orEmpty() || litter != calving.litterSize || lambing.place != null) {
            CalvingDetailsSync.save(db, mother, calving, litter, note.ifEmpty { null }, lambing.place)
        }
        saveMilk(db, mother, calving, lambing.milk)
        model._cowsDetails.value = model.cowsDetails?.toList()
        OfflineHub.requestSync()
        return true
    }

    //the milk is a change of its own, after the lambing: a server without its column (calving_milk.sql) refuses only it. the calving is looked for again,
    //because the note put a new object in the list
    fun saveMilk(db: LocalDb, ewe: Mom, calving: Calving, milk: Int?) {
        val id = ewe.id
        if (milk == null || id == null) return
        val saved = ewe.calvings.firstOrNull { it.calvedAt == calving.calvedAt && it.outcome == calving.outcome } ?: return
        val fixed = saved.copy(milkScore = milk)
        ewe.calvings = ewe.calvings.map { if (it === saved) fixed else it }
        ewe.pendingSync = true
        db.saveCow(ewe)
        CalvingChangeSync.queueEdit(db, id, saved, saved.calvedAt, LambingChange.fields(saved, fixed))
    }

    //the lambs are saved as seen with their mother, so she was seen too: without it the list said "the lamb was seen, the mother was not". a later sighting stays
    private fun markSeen(model: MyViewModelSupbase, ewe: Mom, seen: Long, now: Long) {
        if ((ewe.last_seen_at ?: 0L) >= seen) return
        //markSeenNow keeps the day before, for the undo in the grid
        if (seen == now) ewe.markSeenNow(now) else ewe.last_seen_at = seen
        model.dbUpdateCowDetails(ewe, LAST_SEEN_AT_TYPE)
        model.tours.dbLoadTourState()
    }

    private fun eweOf(model: MyViewModelSupbase, id: Int): Mom? = model.cowsDetails?.firstOrNull { it.id == id } as? Mom
}
