package com.israel.cowboyfriend.classes

/** the group of an animal and its own grazing area at one moment */
data class Place(val groupId: String?, val pastureId: String?)

/** an animal that a change moved: where it was, and where the change put it */
class AnimalChange(val id: Int, val before: Place, val after: Place)

/** a group that a change wrote: as it was (null: the change made it), and as the change left it */
class GroupDiff(val before: CowGroup?, val after: CowGroup)

/**
 * A change of many animals or of a group that can be taken back (a save of the screen of a group, a move of a group to another area or into another
 * group, a removal, a treatment of a group). only what still is as the change left it goes back, so what was changed since is not undone. [label] says
 * what the change did; [treatmentId] is the treatment that was recorded, which the undo removes
 */
class GroupUndo(val label: String, val animals: List<AnimalChange>, val groups: List<GroupDiff>, val treatmentId: String? = null) {

    /** the animals that still are where the change put them; [now] is where an animal is (null: it is not in the list any more) */
    fun animalsToRestore(now: (Int) -> Place?): List<AnimalChange> = animals.filter { now(it.id) == it.after }

    /**
     * the groups to write to take the change back, at the time [at]: a group that still is as the change left it goes back to what it was, and one that the
     * change made is archived. [now] are the groups as they are
     */
    fun groupsToRestore(now: List<CowGroup>, at: String): List<CowGroup> = groups.mapNotNull { diff ->
        val current = now.firstOrNull { it.id == diff.after.id } ?: return@mapNotNull null
        if (!looksLike(current, diff.after)) return@mapNotNull null
        val old = diff.before ?: return@mapNotNull current.copy(archived = true, archivedAt = at)
        old.copy(pastureSince = if (old.pastureId != current.pastureId) at else current.pastureSince)
    }

    companion object {
        //what a user sees of a group (the times are left out: the phone and the server write them differently)
        private fun looksLike(a: CowGroup, b: CowGroup): Boolean =
            a.name == b.name && a.kind == b.kind && a.color == b.color && a.pastureId == b.pastureId && a.season == b.season && a.archived == b.archived

        /**
         * what changed between two moments (the places of the animals by id, and the groups), or null when nothing that is worth taking back did: no animal
         * moved, and no group moved to another area or was removed (a new name alone, or a new empty group, is changed again on the screen of the group)
         */
        fun of(
            label: String, animalsBefore: Map<Int, Place>, animalsAfter: Map<Int, Place>, groupsBefore: List<CowGroup>, groupsAfter: List<CowGroup>
        ): GroupUndo? {
            val animals = animalsAfter.mapNotNull { (id, after) ->
                animalsBefore[id]?.takeIf { it != after }?.let { AnimalChange(id, it, after) }
            }
            val groups = groupsAfter.mapNotNull { after ->
                val before = groupsBefore.firstOrNull { it.id == after.id }
                if (before != null && looksLike(before, after)) null else GroupDiff(before, after)
            }
            val moved = groups.any { it.before != null && (it.before.pastureId != it.after.pastureId || it.before.archived != it.after.archived) }
            return if (animals.isEmpty() && !moved) null else GroupUndo(label, animals, groups)
        }
    }
}
