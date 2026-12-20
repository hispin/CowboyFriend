package com.israel.cowboyfriend.classes

/**
 * Whether an event is still going on. an open event is one that the animal still has (a problem that is not solved, a pregnancy
 * that has not ended); it is closed when it is over. this is not the same as "treated": an animal can be in treatment and the
 * event is still open (see [Event.isTreated])
 */
enum class EventStatus(val stored: String) {
    OPEN("open"),
    CLOSED("closed");

    companion object {
        //the status of a saved text; OPEN for an empty or unknown text
        fun fromStored(text: String?): EventStatus = entries.firstOrNull { it.stored == text?.trim()?.lowercase() } ?: OPEN
    }
}

/**
 * Something that happened to one animal and has a start and, when it is over, an end: a medical problem, an injury, an attack of
 * an animal, a pregnancy, a suspected abortion, a death. the animal holds its events ([Cow.events]); the table that will hold them
 * is one table with the type of the event and the fields of the type. this class holds what all the events share, the classes that
 * inherit from it (each in its own file) hold the fields of their own.
 *
 * the treatments of an event are not in the event: a [Treatment] is an independent record (it can be given to a whole group at once),
 * and it points to the events that it treats ([Treatment.eventIds]). so an event is "treated" when a treatment points to it, which is
 * worked out ([isTreated]) and never saved as a flag. each type has its own rule for when the animal needs attention because of it
 * ([needsAttention]), so the list does not need a check for every type.
 *
 * this class is not used by the app yet (there is no table for it); the next stages add the table, the loading and the screens, and
 * then the events replace the health problems of the animal (Cow.healthIssues)
 */
sealed class Event(
    //the id of the event (a uuid made on the phone); null until it is saved
    var id: String?,
    //the animal that it happened to, by id
    var animalId: Int?,
    //the day it started (milliseconds)
    var openedAt: Long
) {
    //open until it is over, then closed on the day [closedAt]
    var status: EventStatus = EventStatus.OPEN
    var closedAt: Long? = null
    //what happened, a free text (written or dictated)
    var description: String? = null
    //where it happened (the position of the phone when it was recorded), when it matters (an injury, an attack, a death)
    var latitude: Double? = null
    var longitude: Double? = null
    //who recorded it and when
    var recordedBy: String? = null
    var recordedAt: Long? = null

    //true while the event goes on
    fun isOpen(): Boolean = status == EventStatus.OPEN

    //the event is over: it is closed on [at]
    fun close(at: Long = System.currentTimeMillis()) {
        status = EventStatus.CLOSED
        closedAt = at
    }

    //the day of the event is fixed: an event of one day (a death, a check) is also closed on it, and no event is closed before it began
    fun moveTo(at: Long) {
        val end = closedAt
        if (end != null && (end == openedAt || end < at)) closedAt = at
        openedAt = at
    }

    //true when a treatment of [treatments] (the treatments of the animal) points to this event; false for an event that was not saved yet
    fun isTreated(treatments: List<Treatment>): Boolean {
        val eventId = id ?: return false
        return treatments.any { it.treats(eventId) }
    }

    //true for the events that are problems of the animal (a medical problem, an injury, an attack); a pregnancy and a death are not
    open fun isProblem(): Boolean = false

    //true when the animal needs attention because of this event; by default never. a problem needs attention while it is open and
    //not treated, a suspected abortion while it is open (see the types)
    open fun needsAttention(treatments: List<Treatment>): Boolean = false
}
