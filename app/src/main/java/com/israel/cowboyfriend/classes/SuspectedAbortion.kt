package com.israel.cowboyfriend.classes

/**
 * A suspicion that a pregnant animal aborted ("not entered pregnancy / suspected of abortion" in the list of fields for Ofer). it is open until
 * it is decided: when the abortion is confirmed, it is recorded as a [Calving] with the outcome ABORTED (Binyamin: "abortions are recorded as a
 * calving"), which also ends the [Pregnancy]; when the suspicion is ruled out, only this event is closed. it needs attention while it is open,
 * because it waits for a check and not for a treatment
 */
class SuspectedAbortion(
    animalId: Int? = null,
    openedAt: Long = System.currentTimeMillis(),
    //the pregnancy that it is about (the id of the [Pregnancy] event), when it is known
    var pregnancyId: String? = null
) : Event(null, animalId, openedAt) {

    //null while it is not decided, true when the abortion was confirmed, false when the suspicion was ruled out
    var confirmed: Boolean? = null
    //the calving that recorded the abortion (when it was confirmed)
    var calvingId: String? = null

    //the abortion was confirmed: the event is closed and points to the calving that recorded it
    fun confirm(calvingId: String?, at: Long = System.currentTimeMillis()) {
        confirmed = true
        this.calvingId = calvingId
        close(at)
    }

    //the suspicion was ruled out: the event is closed
    fun ruleOut(at: Long = System.currentTimeMillis()) {
        confirmed = false
        close(at)
    }

    override fun needsAttention(treatments: List<Treatment>): Boolean = isOpen()
}
