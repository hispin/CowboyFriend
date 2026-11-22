package com.israel.cowboyfriend.classes

/**
 * An injury of an animal (a wound, a broken leg): a problem with the part of the body and how it happened. it needs attention
 * while it is open and not treated
 */
class Injury(
    animalId: Int? = null,
    openedAt: Long = System.currentTimeMillis(),
    //the part of the body, as it is written ("left hind leg")
    var bodyPart: String? = null,
    //how it happened, as it is written ("a fence", "a fight")
    var cause: String? = null
) : Event(null, animalId, openedAt) {

    override fun isProblem(): Boolean = true

    override fun needsAttention(treatments: List<Treatment>): Boolean = isOpen() && !isTreated(treatments)
}
