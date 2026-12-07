package com.israel.cowboyfriend.classes

import java.util.UUID

/** what a pregnancy check found. [stored] is the text that is kept in the data of the event (do not change it) */
enum class CheckResult(val stored: String) {
    PREGNANT("pregnant"),
    EMPTY("empty"),
    UNCLEAR("unclear");

    companion object {
        //an unknown or missing text says nothing about the animal, so it is "unclear"
        fun fromStored(text: String?): CheckResult = entries.firstOrNull { it.stored == text?.trim()?.lowercase() } ?: UNCLEAR
    }
}

/**
 * A pregnancy check of a [Mom]: the day it was done ([openedAt]) and what it found. it is a fact of one day and not a state that goes on,
 * so it is closed from the start and never needs attention. what it changes about the pregnancy is in [PregnancyChecks.effects]
 */
class PregnancyCheck(
    animalId: Int? = null,
    checkedAt: Long = System.currentTimeMillis(),
    var result: CheckResult = CheckResult.UNCLEAR
) : Event(null, animalId, checkedAt) {
    init {
        close(checkedAt)
    }
}

/** the rules of the pregnancy checks, apart from the screens, so they can be tested without a phone */
object PregnancyChecks {

    //a living mother can be checked, also one that is recorded as pregnant (the check confirms it, or finds that she is not)
    fun canCheck(cow: Cow): Boolean = cow is Mom && !cow.isCorpse

    /**
     * the check that tells about [cow] now, or null when she was not checked in the present round: a check from before her last calving (or
     * abortion) is of the pregnancy that is over; "empty" and "unclear" are out of date once a pregnancy was recorded after them; "pregnant" is out of
     * date when she is not recorded as pregnant any more
     */
    fun current(cow: Cow): PregnancyCheck? {
        val mom = cow as? Mom ?: return null
        val last = mom.events.filterIsInstance<PregnancyCheck>()
            .maxWithOrNull(compareBy<PregnancyCheck> { it.openedAt }.thenBy { it.recordedAt ?: 0L }) ?: return null
        val calvedAt = maxOf(mom.calvings.maxOfOrNull { it.calvedAt } ?: 0L, mom.lastCalvingAt ?: 0L)
        if (calvedAt > last.openedAt) return null
        val stillTrue = if (last.result == CheckResult.PREGNANT) {
            PregnancyEvents.isPregnant(mom)
        } else {
            mom.events.none { it is Pregnancy && it.openedAt > last.openedAt }
        }
        return last.takeIf { stillTrue }
    }

    /**
     * what the check [event] changes about the pregnancy of [cow] (nothing for another kind of event): "pregnant" confirms the open pregnancy, or opens
     * one (without a mating day, so without an expected day); "empty" ends an open pregnancy that began before the check; "unclear" changes nothing.
     * gives back the events that changed, to be saved with the check; a new pregnancy is added to the animal here
     */
    fun effects(cow: Cow, event: Event, now: Long, recordedBy: String?): List<Event> {
        if (event !is PregnancyCheck) return emptyList()
        val open = PregnancyEvents.openPregnancy(cow)
        return when (event.result) {
            CheckResult.PREGNANT -> {
                val pregnancy = open ?: Pregnancy(cow.id, event.openedAt).also {
                    it.id = UUID.randomUUID().toString()
                    it.recordedBy = recordedBy
                    it.recordedAt = now
                    cow.events = (listOf(it) + cow.events).sortedByDescending { saved -> saved.openedAt }
                }
                pregnancy.confirmedAt = event.openedAt
                listOf(pregnancy)
            }
            CheckResult.EMPTY -> if (open != null && open.openedAt <= event.openedAt) {
                open.end(null, event.openedAt)
                listOf(open)
            } else emptyList()
            CheckResult.UNCLEAR -> emptyList()
        }
    }
}
