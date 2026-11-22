package com.israel.cowboyfriend.classes

/**
 * A medical problem of an animal: the event that replaces an entry of the list of health problems (Cow.healthIssues). it needs
 * attention while it is open and not treated
 */
class MedicalProblem(
    animalId: Int? = null,
    openedAt: Long = System.currentTimeMillis(),
    //the problem, a code of [HealthIssues] (for example "lameness"), or "other:text"
    var healthIssueCode: String? = null,
    //what the vet found, a free text
    var diagnosis: String? = null
) : Event(null, animalId, openedAt) {

    override fun isProblem(): Boolean = true

    override fun needsAttention(treatments: List<Treatment>): Boolean = isOpen() && !isTreated(treatments)
}
