package com.israel.cowboyfriend.classes

/**
 * An animal that was attacked by another animal (a wolf, a jackal, a dog): the place of the event ([Event.latitude], [Event.longitude])
 * and the predator make the statistics of the attacks by area possible. it is a problem: it needs attention while it is open and not
 * treated. when the attack ended with an injury or a death, those are events of their own
 */
class Attack(
    animalId: Int? = null,
    openedAt: Long = System.currentTimeMillis(),
    //the animal that attacked, as it is written ("wolf", "jackal", "dog"); null when it is not known
    var predator: String? = null
) : Event(null, animalId, openedAt) {

    override fun isProblem(): Boolean = true

    override fun needsAttention(treatments: List<Treatment>): Boolean = isOpen() && !isTreated(treatments)
}
