package com.israel.cowboyfriend.classes

/**
 * A pregnancy of a [Mom]: an event with a start (the mating or the day it was found) and an end (the calving, or an abortion). it is a state of the
 * animal and not a kind of animal, so it is not a class that inherits from [Cow]: a mother is pregnant, then not, then pregnant again, and she can be
 * pregnant and raising a calf at the same time. it is open while the animal is pregnant; it is closed by a calving ([end]). it is not a problem and
 * never needs attention by itself. the fields come from "mating: the day and the bull" and "the expected calving day, and a warning before it" of the
 * card of the cow in the lists of fields for Ofer and for Binyamin
 */
class Pregnancy(
    animalId: Int? = null,
    openedAt: Long = System.currentTimeMillis(),
    //the day of the mating
    var matingDate: Long? = null,
    //the bull (the ram) of the mating, by id; null when it is not known
    var sireId: Int? = null,
    //the day the calving is expected
    var expectedCalvingDate: Long? = null
) : Event(null, animalId, openedAt) {

    //the day the pregnancy was confirmed (a check by the vet), null when it was not confirmed
    var confirmedAt: Long? = null
    //the calving that ended it (the id of the [Calving]), null while it goes on
    var endedByCalvingId: String? = null

    //the pregnancy is over: the calving that ended it is kept, and the event is closed on [at]
    fun end(calvingId: String?, at: Long = System.currentTimeMillis()) {
        endedByCalvingId = calvingId
        close(at)
    }

    //how many days are left to the expected calving at [now] (negative when it is late); null when there is no expected day
    fun daysToCalving(now: Long = System.currentTimeMillis()): Int? =
        expectedCalvingDate?.let { Math.floorDiv(it - now, DAY_MILLIS).toInt() }

    //true when the pregnancy goes on and the calving is expected in [withinDays] days or less, or is late: the warning before the calving
    fun isCalvingNear(withinDays: Int, now: Long = System.currentTimeMillis()): Boolean =
        isOpen() && (daysToCalving(now)?.let { it <= withinDays } ?: false)

    companion object {
        private const val DAY_MILLIS = 86_400_000L

        //the average days of a pregnancy: a cow about 283, a ewe about 147 (it differs a little between breeds)
        const val CATTLE_GESTATION_DAYS = 283
        const val SHEEP_GESTATION_DAYS = 147

        //the expected day of the calving from the day of the mating and the days of the pregnancy of the animal
        fun expectedFrom(matingDate: Long, gestationDays: Int): Long = matingDate + gestationDays * DAY_MILLIS
    }
}
