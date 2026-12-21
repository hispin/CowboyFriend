package com.israel.cowboyfriend.classes

/**
 * How a calving ended. the fields of "the card of the calving" in the lists of fields for Ofer (cattle) and for Binyamin (sheep):
 * "result: a live calf / a dead calf / an abortion". the saved text of the first two is the one that the column calf_outcome of
 * the table calvings holds today ('alive' / 'dead'); an abortion is new. a calving with twins where one is born dead is
 * [ALIVE] (the dead one is recorded as a dead animal in the herd)
 */
enum class CalvingOutcome(val stored: String) {
    //a calf (or more) born alive: the calf is a row in the herd
    ALIVE("alive"),
    //a calf born dead: it has no row of its own in the herd (a calving without a calf, as the table calvings records it today)
    DEAD("dead"),
    //the cow aborted: she is a mother with no calf; the calving is the record of it (Ofer: "suspected of abortion / aborted")
    ABORTED("aborted");

    companion object {
        //the outcome of a saved text; ALIVE for an empty or unknown text, like the default of the column calf_outcome
        fun fromStored(text: String?): CalvingOutcome = entries.firstOrNull { it.stored == text?.trim()?.lowercase() } ?: ALIVE
    }
}

/**
 * One calving of a [Mom]: the event itself, a class of its own and not a number inside the mother. a mother has a list of
 * calvings (her number of calvings is the size of it, her calves are the calves of her calvings), and the card of the calving opens
 * from the card of the mother and from the card of the calf. the fields come from the screens "new calving" and "card of a calving"
 * of the lists of fields for Ofer and for Binyamin; the table calvings (supabase/calvings.sql) already holds most of them.
 * this class is not used by the app yet, it only describes the calving; the next stages connect it to the table and the screens.
 *
 * the animals are kept by their id (like momId of [Cow]), not as objects, so a calving is saved and sent as it is
 */
data class Calving(
    //the id of the calving (the column id of the table calvings, a uuid); null until the calving is saved
    var id: String? = null,
    //the mother (Ofer: "the cow", Binyamin: "the ewe"): the id of her row (column mother_id). a calving always has one
    var motherId: Int? = null,
    //the day of the calving, milliseconds (column calved_at); the default of the new calving screen is today
    var calvedAt: Long = System.currentTimeMillis(),
    //the father (Ofer: "the bull", Binyamin: "the ram"): the id of the bull row, null when it is not known (several bulls graze with the herd)
    var sireId: Int? = null,
    //how many were born: 1 single, 2 twins, 3 triplets (Binyamin lists triplets, Ofer single and twins)
    var litterSize: Int = 1,
    //how the calving went, the number of CalvingDifficulty: no help, an easy pull, a hard pull, a caesarean, a wrong position (column difficulty)
    var difficulty: Int = CalvingDifficulty.NONE,
    //how it ended: a live calf, a dead calf or an abortion
    var outcome: CalvingOutcome = CalvingOutcome.ALIVE,
    //the calves of this calving that are rows in the herd (the column calf_id holds one of them today); empty for a dead calf and an abortion
    var calfIds: List<Int> = emptyList(),
    //where the calving was found (the position of the phone when it was recorded)
    var latitude: Double? = null,
    var longitude: Double? = null,
    //a free note, written or dictated (the comment of the screen)
    var notes: String? = null,
    //how much milk the mother had, 1 (very little) to MAX_MILK (a lot), null when it was not recorded (column milk_score, calving_milk.sql)
    var milkScore: Int? = null,
    //who recorded it and when (the columns recorded_by and created_at)
    var recordedBy: String? = null,
    var recordedAt: Long? = null
) {
    //a calving that needed a hard pull or worse: the mother is watched after it, and the alert before her next calving uses it
    fun isHard(): Boolean = CalvingDifficulty.isHard(difficulty)

    //true when the calving gave more than one animal (twins and more)
    fun isMultiple(): Boolean = litterSize > 1

    companion object {
        const val MAX_MILK = 5

        //two calves of the same mother that were born less than this far from each other (half a day, before or after) are of one calving: the
        //twins that are entered one after the other. a cow does not calve twice in a day, so the second calf joins the calving of the first
        const val SAME_CALVING_MILLIS = 12 * 60 * 60 * 1000L
    }
}
