package com.israel.cowboyfriend.classes

/**
 * What was done: a vaccine, a medicine, pest control (ticks, flies, worms), or an action (for example shearing the lambs). the first field of the screen "treatment / vaccine"
 * in the lists of fields for Ofer and for Binyamin: "type: a vaccine / a medicine / an action"
 */
enum class TreatmentType(val stored: String) {
    VACCINE("vaccine"),
    MEDICINE("medicine"),
    //against ticks, flies and worms (the server takes it after supabase/treatment_pest_control.sql)
    PEST_CONTROL("pest_control"),
    ACTION("action");

    companion object {
        //the type of a saved text; MEDICINE for an empty or unknown text
        fun fromStored(text: String?): TreatmentType = entries.firstOrNull { it.stored == text?.trim()?.lowercase() } ?: MEDICINE
    }
}

/**
 * One treatment or vaccination, a class of its own. it is saved once, also when it was given to a whole group (a vaccine of 300
 * ewes is one treatment), and it shows in the card of every animal that got it: the animals are kept by their id in [animalIds], and the
 * card of an animal finds its treatments by its id (the same way as a mother finds her calves). it is entered in two ways, for a group
 * (a group and a product, one tap) or for one animal (from its card, or in a tour).
 *
 * the fields come from the screen "treatment / vaccine" of the lists of fields for Ofer (cattle) and for Binyamin (sheep). this class
 * is not used by the app yet and there is no table for it; the next stages add the table and the screens
 */
data class Treatment(
    //the id of the treatment (a uuid made on the phone, so a treatment that is sent twice is not saved twice); null until it is saved
    var id: String? = null,
    //what was done
    var type: TreatmentType = TreatmentType.MEDICINE,
    //the day it was given (the default of the screen is today), milliseconds
    var date: Long = System.currentTimeMillis(),
    //the name of the product (the app remembers the last one), the dose as it is written ("5 ml"), and the batch number of the product
    var productName: String? = null,
    var dose: String? = null,
    var batchNumber: String? = null,
    //to whom it was given: one animal, several animals or a whole group. the animals that got it, by id; when it was given to a whole
    //group, [groupId] is the group (the group is not a class yet, so it is its id as text) and [animalIds] are the animals that were in it
    var animalIds: List<Int> = emptyList(),
    var groupId: String? = null,
    //why: a free text, and the health problem that it is for (a code of HealthIssues, for example "lameness"), when there is one
    var reason: String? = null,
    var healthIssueCode: String? = null,
    //the events that it treats, by id (a medicine for three lame cows is one treatment that points to the three events; a vaccine of a
    //whole group points to none). the link is here and not in the event, so adding a treatment does not change the row of the event
    var eventIds: List<String> = emptyList(),
    //who treated: the person or the vet
    var administeredBy: String? = null,
    //the animal is in treatment until this day (what is open now), milliseconds; null when it is not a treatment that goes on
    var treatedUntil: Long? = null,
    //the next dose: the day, and how many days before it to remind
    var nextDoseDate: Long? = null,
    var reminderDaysBefore: Int? = null,
    //the waiting time: the milk or the meat of the animal cannot be used until this day (Ofer: the meat, Binyamin: the milk or the meat)
    var milkWithdrawalUntil: Long? = null,
    var meatWithdrawalUntil: Long? = null,
    //what it cost, and a free note
    var cost: Double? = null,
    var notes: String? = null,
    //where the animal was when it was treated, as it is written ("in the pen", "in the pasture"); null when it was not written. the column
    //location of the table treatments (supabase/treatments_location.sql)
    var location: String? = null,
    //who recorded it and when
    var recordedBy: String? = null,
    var recordedAt: Long? = null
) {
    //true when it was given to a whole group in one tap
    fun isForGroup(): Boolean = groupId != null

    //true when the animal with this id got it
    fun appliesTo(animalId: Int): Boolean = animalId in animalIds

    //true when it treats the event with this id
    fun treats(eventId: String): Boolean = eventId in eventIds

    //true when the animal is still in treatment at [now] (the day of [treatedUntil] counts)
    fun isOpen(now: Long = System.currentTimeMillis()): Boolean = treatedUntil?.let { now <= it } ?: false

    //true when the milk or the meat cannot be used yet at [now]
    fun isInWithdrawal(now: Long = System.currentTimeMillis()): Boolean =
        (milkWithdrawalUntil?.let { now <= it } ?: false) || (meatWithdrawalUntil?.let { now <= it } ?: false)

    //true when the next dose is near or late at [now]: from [reminderDaysBefore] days before its day (the day itself when there is no
    //reminder) and on; false when there is no next dose
    fun isNextDoseDue(now: Long = System.currentTimeMillis()): Boolean {
        val next = nextDoseDate ?: return false
        return now >= next - (reminderDaysBefore ?: 0) * DAY_MILLIS
    }

    private companion object {
        const val DAY_MILLIS = 86_400_000L
    }
}
