package com.israel.cowboyfriend.UI.ewe

import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.global.CowLabels
import java.util.Calendar

/**
 * What the card of a ewe shows, worked out from the ewe and the list of the flock, without texts and without the screen (so it is tested on its own).
 * an abortion is in the list of the lambings but it is never counted as one
 */
object EweCard {

    /** the four numbers of the summary. [withoutDetails]: lambings that are counted but have no record (from before she came to the flock) */
    data class Summary(val lambings: Int, val lambs: Int, val survived: Int, val abortions: Int, val withoutDetails: Int)

    /** one line of the table of the lambings; [males] and [females] are of the lambs that are in the list, [died] counts the lambs that are dead */
    data class Lambing(val calving: Calving, val lambs: Int, val males: Int, val females: Int, val died: Int, val numbered: List<Cow>, val isFirst: Boolean) {
        val aborted: Boolean get() = calving.outcome == CalvingOutcome.ABORTED
    }

    /** one line of "other events"; [day] is 0 when it is not known */
    sealed class Other(val day: Long) {
        class OfEvent(val event: Event) : Other(event.openedAt)
        class OfTreatment(val treatment: Treatment) : Other(treatment.date)
        class OfWeighing(val weighing: Weighing) : Other(weighing.weighedAt)
        class Weaned(at: Long) : Other(at)
    }

    /** the lambings of [ewe], the newest first (a lambing without a day is last) */
    fun lambings(ewe: Mom, flock: List<Cow>): List<Lambing> {
        val byId = flock.associateBy { it.id }
        //the oldest lambing is "her first" only when every lambing that is counted has a record and a day
        val real = ewe.calvings.filter { it.outcome != CalvingOutcome.ABORTED }
        val first = real.minByOrNull { it.calvedAt }?.takeIf { count(ewe) == real.size && it.calvedAt > 0 }
        return ewe.calvings.sortedByDescending { it.calvedAt }.map { calving ->
            val lambs = calving.calfIds.mapNotNull { byId[it] }
            val born = born(calving)
            Lambing(
                calving = calving, lambs = born,
                males = lambs.count { CowLabels.genderIndex(it.gender) == 0 },
                females = lambs.count { CowLabels.genderIndex(it.gender) == 1 },
                died = if (calving.outcome == CalvingOutcome.DEAD) born else lambs.count { it.isCorpse },
                numbered = lambs.filter { it.number != null },
                isFirst = calving === first
            )
        }
    }

    fun summary(ewe: Mom, flock: List<Cow>): Summary {
        val real = lambings(ewe, flock).filter { !it.aborted }
        val lambs = real.sumOf { it.lambs }
        val counted = count(ewe)
        return Summary(counted, lambs, lambs - real.sumOf { it.died }, ewe.abortionsCount(), counted - real.size)
    }

    //how many lambings she had: the number that the list of the ewes shows, and never less than the lambings that have a record
    private fun count(ewe: Mom): Int = maxOf(ewe.num_of_calvings ?: 0, ewe.totalCalvings())

    //how many lambs a lambing gave (none for an abortion)
    private fun born(calving: Calving): Int =
        if (calving.outcome == CalvingOutcome.ABORTED) 0 else maxOf(calving.litterSize, calving.calfIds.size, 1)

    /** everything that is not a lambing: what is still open first, and then the newest first */
    fun others(ewe: Cow): List<Other> =
        (ewe.events.map { Other.OfEvent(it) } + ewe.treatments.map { Other.OfTreatment(it) } +
            ewe.weighings.map { Other.OfWeighing(it) } + listOfNotNull(ewe.weanedAt?.let { Other.Weaned(it) }))
            .sortedWith(compareByDescending<Other> { isOpen(it, ewe) }.thenByDescending { it.day })

    /** true for a line of an event that is still open (nothing is open in a dead ewe) */
    fun isOpen(other: Other, ewe: Cow): Boolean = !ewe.isCorpse && other is Other.OfEvent && staysOpen(other.event)

    /** how many days passed from the day [from] to the day of [now] (0 on the same day), by the calendar */
    fun daysOpen(from: Long, now: Long): Int {
        fun noon(at: Long) = Calendar.getInstance().apply {
            timeInMillis = at
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        return Math.round((noon(now) - noon(from)) / 86_400_000.0).toInt().coerceAtLeast(0)
    }

    /** true for an event that stays at the top of the card until it is closed: an open problem, or a suspected abortion that waits for a check */
    fun staysOpen(event: Event): Boolean = event.isOpen() && (event.isProblem() || event is SuspectedAbortion)

    /** true while something of [animal] is open; an animal from before there were events has only the list of its problems */
    fun hasOpen(animal: Cow): Boolean = !animal.isCorpse &&
        if (animal.events.isEmpty()) animal.healthIssues.any { it != HealthEvents.PREGNANT } else animal.events.any { staysOpen(it) }

    /** her age in whole years at [now] */
    fun ageYears(bornAt: Long, now: Long): Int {
        val born = Calendar.getInstance().apply { timeInMillis = bornAt }
        val today = Calendar.getInstance().apply { timeInMillis = now }
        val years = today.get(Calendar.YEAR) - born.get(Calendar.YEAR)
        born.add(Calendar.YEAR, years)
        return (if (born.after(today)) years - 1 else years).coerceAtLeast(0)
    }
}

