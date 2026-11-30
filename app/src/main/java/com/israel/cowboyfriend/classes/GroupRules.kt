package com.israel.cowboyfriend.classes

/**
 * The rules of the groups, without screens and storage (so they are tested): where an animal grazes, and what happens to it when it moves.
 * an animal grazes where its group is. its own area ([Cow.pastureId]) is kept only when it is somewhere else than its group (an exception, for example
 * in the corral), or when its group has no area (or it has no group)
 */
object GroupRules {

    /** the area the animal is in: its own, and without one the area of its group */
    fun pastureOf(cow: Cow, group: CowGroup?): String? = cow.pastureId ?: group?.pastureId

    /** true when the animal grazes apart from its group: both have an area and they differ */
    fun isApart(cow: Cow, group: CowGroup?): Boolean {
        val shared = group?.pastureId ?: return false
        val own = cow.pastureId ?: return false
        return own != shared
    }

    /**
     * the own area of an animal whose own area is [own] and that moves from the group [from] to [to] (null: no group). a new group with an area takes the
     * animal there (no own area); otherwise the animal stays where it was
     */
    fun areaAfterMove(own: String?, from: CowGroup?, to: CowGroup?): String? =
        if (to?.pastureId != null) null else own ?: from?.pastureId

    /**
     * the own area of a member when the area of its group changes from [old] to [new]. the first area of a group takes everybody there; a later move takes
     * along those who had no own area, and an animal that was apart stays apart unless the group came to it or [bringApart] takes it too; a group that
     * loses its area leaves its animals where they were
     */
    fun areaAfterGroupMove(own: String?, old: String?, new: String?, bringApart: Boolean = false): String? = when {
        new == null -> own ?: old
        bringApart || old == null || own == new -> null
        else -> own
    }

    /**
     * the own area of an animal whose group [from] moves as a whole into [to]: like any move (see [areaAfterMove]), except that an animal that was apart
     * stays where it is unless [bringApart]
     */
    fun areaAfterMerge(cow: Cow, from: CowGroup, to: CowGroup, bringApart: Boolean): String? =
        if (!bringApart && isApart(cow, from)) cow.pastureId?.takeIf { it != to.pastureId } else areaAfterMove(cow.pastureId, from, to)

    /** the living animals of the group */
    fun members(cows: List<Cow>, groupId: String): List<Cow> = cows.filter { it.groupId == groupId && !it.isCorpse }

    /** true when another group (not archived, not [exceptId]) already has this name, whatever the case of the letters is */
    fun nameTaken(groups: List<CowGroup>, name: String, exceptId: String?): Boolean =
        groups.any { !it.archived && it.id != exceptId && it.name.trim().equals(name.trim(), ignoreCase = true) }

    /** the living calves that are not weaned yet of the mothers with the ids [motherIds] */
    fun calvesOf(cows: List<Cow>, motherIds: Set<Int>): List<Calf> =
        cows.filterIsInstance<Calf>().filter { !it.isCorpse && !it.isWeaned() && it.momId != null && it.momId in motherIds }
}
