package com.israel.cowboyfriend.UI.groups

import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.GroupRules

/** what a save of the screen of a group changes: who joins, who leaves, and the calves that would be separated from their mothers */
class GroupPlan(val join: List<Cow>, val leave: List<Cow>, val fromOtherGroup: Int, val calvesToJoin: List<Cow>, val calvesToLeave: List<Cow>)

/**
 * The choice of the animals of a group on its screen. an animal is chosen when it is a member already; what the user set on an animal wins over that.
 * [animals] are the living animals, [members] the ids of the animals that are in the group now
 */
class GroupSelection(val animals: List<Cow>, private val members: Set<Int>) {

    private val byHand = HashMap<Int, Boolean>()

    //the animals that were added on this screen, the last one first
    private val added = ArrayList<Int>()

    /**
     * the animals that the list shows; it only shows, it does not choose. a typed number looks in all the animals (whatever the filter is) for those whose
     * number starts with it, the exact number first; without a number these are the animals of [filter] (null: all), or of the group [fromGroup]
     */
    fun shown(filter: CowFilter?, search: String, fromGroup: String? = null): List<Cow> {
        if (search.isEmpty() && fromGroup != null) return animals.filter { it.groupId == fromGroup }
        if (search.isEmpty()) return animals.filter { filter == null || filter.matches(it) }
        return animals.filter { it.number?.toString()?.startsWith(search) == true }.sortedByDescending { it.number.toString() == search }
    }

    /** the one animal that a typed number means: the only one with exactly this number, or the only one that starts with it; null when it is not clear */
    fun meantBy(search: String): Cow? {
        if (search.isEmpty()) return null
        val shown = shown(null, search)
        val exact = shown.filter { it.number.toString() == search }
        return if (exact.isEmpty()) shown.singleOrNull() else exact.singleOrNull()
    }

    fun isChosen(cow: Cow): Boolean {
        val id = cow.id ?: return false
        return byHand[id] ?: (id in members)
    }

    /** a tap on an animal */
    fun toggle(cow: Cow) {
        val id = cow.id ?: return
        byHand[id] = !isChosen(cow)
        follow(id, cow)
    }

    /** the animal goes in; one that is in already stays in */
    fun add(cow: Cow) {
        if (!isChosen(cow)) toggle(cow)
    }

    //keeps the order of the added ones
    private fun follow(id: Int, cow: Cow) {
        added.remove(id)
        if (isChosen(cow)) added.add(0, id)
    }

    /** all of [cows] at once go in or out; an animal that is back to what it was is not "set by hand" any more */
    fun setAll(cows: List<Cow>, chosen: Boolean) {
        for (cow in cows) {
            val id = cow.id ?: continue
            val before = isChosen(cow)
            if (chosen == (id in members)) byHand.remove(id) else byHand[id] = chosen
            if (before != chosen) follow(id, cow)
        }
    }

    /** the chosen animals: the ones that were added on this screen first (the last one at the head), then the others in the order of the list */
    fun chosen(): List<Cow> {
        val places = added.withIndex().associate { (place, id) -> id to place }
        return animals.filter { isChosen(it) }.sortedBy { places[it.id] ?: Int.MAX_VALUE }
    }

    /** whether the choice is not the one that is saved */
    fun isChanged(): Boolean = animals.any { isChosen(it) != (it.id in members) }

    /** what a save changes in the group [groupId] */
    fun plan(groupId: String): GroupPlan {
        val join = animals.filter { isChosen(it) && it.id !in members }
        val leave = animals.filter { !isChosen(it) && it.id in members }
        //a calf goes with its mother, unless the user set it by hand
        val calvesToJoin = GroupRules.calvesOf(animals, join.mapNotNull { it.id }.toSet()).filter { !isChosen(it) && byHand[it.id] != false }
        val calvesToLeave = GroupRules.calvesOf(animals, leave.mapNotNull { it.id }.toSet())
            .filter { isChosen(it) && it.id in members && byHand[it.id] != true }
        val fromOther = join.count { it.groupId != null && it.groupId != groupId }
        return GroupPlan(join, leave, fromOther, calvesToJoin, calvesToLeave)
    }
}
