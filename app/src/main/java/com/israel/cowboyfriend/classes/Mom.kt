package com.israel.cowboyfriend.classes

/**
 * A first-cow (a heifer that has not calved yet) or a cow: the animals that calve. it holds what is only about calving: the
 * number of calvings and the last calving. (the calves of a mother are not kept here: they are the animals whose mother is her,
 * found by [Cow.momId], and later the calves of her [Calving]s)
 */
class Mom(
    number: Int?, number_mom: Int?, gender: String?, image_url: String?, user_id: String?, comment: String?,
    latitude: Double?, longitude: Double?, location_updated_at: Long?, last_seen_at: Long?,
    cowType: String?, isMarkedTag: Boolean?
) : Cow(
    number, number_mom, gender, image_url, user_id, comment, latitude, longitude, location_updated_at, last_seen_at,
    cowType, isMarkedTag
) {
    //how many times the cow calved (column num_of_calvings); null when it is not known
    var num_of_calvings: Int? = null
    //true when the edit window changed the number of calvings: only then is it sent to the database (see dbUpdateCowDetails)
    var calvingsChanged: Boolean = false
    //the last calving of a mother (read from the table calvings when the list is loaded, never saved with the cow): the day,
    //how it went, and how many of her calvings were hard. null / 0 when there is none
    var lastCalvingAt: Long? = null
    var lastCalvingDifficulty: Int? = null
    var hardCalvings: Int = 0

    //the calvings of this mother, as objects (a [Calving] belongs to its mother, so the mother holds them). like the last calving above
    //they are read from the table calvings when the list is loaded (the table is the truth; the row of the cow on the server does not hold
    //them). they are kept in the copy of the cow on the phone (see CowJson), so they are there without a network. the list is read only: when a calving is added or changed the whole list is replaced by a new one. the calvings that happened before the
    //animal came to the herd have no record, so the size of the list is not the number of calvings (that is num_of_calvings)
    var calvings: List<Calving> = emptyList()

    //how many times the animal calved before it came to the herd (a bought cow: "the number of previous calvings, if known" in the list
    //of fields for Ofer and for Binyamin); null when it is not known. it has no records in [calvings]
    var calvingsBeforeArrival: Int? = null

    //the calvings that are known: the ones before it came to the herd and the ones of the list. the field num_of_calvings is still the
    //number that the table holds and that the screens show; this is the number that will replace it when the list is complete
    //an abortion is in the list (the history of the female) but it is not a calving, so it is not counted here
    fun totalCalvings(): Int = (calvingsBeforeArrival ?: 0) + calvings.count { it.outcome != CalvingOutcome.ABORTED }

    //the calvings that are counted and have no record (they were before the app): what is corrected in the details of the animal
    fun calvingsWithoutRecord(): Int = maxOf(num_of_calvings ?: 0, totalCalvings()) - calvings.count { it.outcome != CalvingOutcome.ABORTED }

    //how many abortions the list holds: the card shows it next to the number of calvings, and it is never part of that number
    fun abortionsCount(): Int = calvings.count { it.outcome == CalvingOutcome.ABORTED }

    //true when the animal calved at least once: the number of calvings that the table holds, or the calvings that are known
    //(an abortion alone does not make a heifer a cow)
    fun hasCalved(): Boolean = (num_of_calvings ?: 0) > 0 || totalCalvings() > 0

    //a heifer (a first-cow): a mother that did not calve yet. it stays a [Mom] when it calves (the class does not change), only this answer does
    fun isHeifer(): Boolean = !hasCalved()

    //the pregnancy that goes on now: the open [Pregnancy] event of the animal, null when there is none
    fun currentPregnancy(): Pregnancy? = events.filterIsInstance<Pregnancy>().firstOrNull { it.isOpen() }

    //true while the animal is pregnant (a state that is worked out from the events, not a flag that is saved)
    fun isPregnant(): Boolean = currentPregnancy() != null

    //the day the calving is expected, from the pregnancy that goes on; null when she is not pregnant or the day is not known
    fun expectedCalvingDate(): Long? = currentPregnancy()?.expectedCalvingDate

    /**
     * puts a calving into the list. a calf that was born alive within half a day of a calving of the list that gave a living calf is a twin: it
     * joins that calving (its calf is added and the litter grows) and no new calving is made. gives back true when [calving] is a new calving
     * of the mother (so her number of calvings grows by one), false when it joined an earlier one (the number does not change)
     */
    fun addCalving(calving: Calving): Boolean {
        val joined = if (calving.outcome == CalvingOutcome.ALIVE) {
            calvings.firstOrNull {
                it.outcome == CalvingOutcome.ALIVE && Math.abs(it.calvedAt - calving.calvedAt) < Calving.SAME_CALVING_MILLIS
            }
        } else null
        if (joined == null) {
            calvings = calvings + calving
            return true
        }
        val calves = (joined.calfIds + calving.calfIds).distinct()
        calvings = calvings.map {
            if (it === joined) it.copy(calfIds = calves, litterSize = maxOf(it.litterSize, calves.size)) else it
        }
        return false
    }

    //the last calving of the list (the latest day), null when the list holds no calving; an abortion is not a calving
    fun lastCalving(): Calving? = calvings.filter { it.outcome != CalvingOutcome.ABORTED }.maxByOrNull { it.calvedAt }

    //how many of the calvings of the list were hard (a hard pull or worse); an abortion is not counted
    fun hardCalvingsInList(): Int = calvings.count { it.outcome != CalvingOutcome.ABORTED && it.isHard() }

    /**
     * the ids of all the calves of this mother, from all her calvings: the way from a mother to her calves (the calf is found in the
     * list of the animals by its id, see Calving.calfIds). each id once, the oldest calving first
     */
    fun calfIds(): List<Int> = calvings.sortedBy { it.calvedAt }.flatMap { it.calfIds }.distinct()

    companion object {
        /**
         * the ids of the mothers that are raising a calf now, from the list of the animals: a mother is raising a calf while a calf that is
         * alive and not weaned points to her (momId). it is worked out in one pass for the whole list (the same way as the names of the mothers
         * are), and nothing is saved, so the state ends by itself when the calf is weaned or dies. a calving without a living calf (a calf born
         * dead, an abortion) does not make her one
         */
        fun nursingMotherIds(animals: List<Cow>): Set<Int> =
            animals.asSequence()
                .filterIsInstance<Calf>()
                .filter { !it.isCorpse && !it.isWeaned() }
                .mapNotNull { it.momId }
                .toSet()
    }

    override fun copyOwnFieldsFrom(other: Cow) {
        if (other !is Mom) return
        calvings = other.calvings
        calvingsBeforeArrival = other.calvingsBeforeArrival
        num_of_calvings = other.num_of_calvings
        calvingsChanged = other.calvingsChanged
        lastCalvingAt = other.lastCalvingAt
        lastCalvingDifficulty = other.lastCalvingDifficulty
        hardCalvings = other.hardCalvings
    }
}
