package com.israel.cowboyfriend.UI.groups

import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.GroupRules

/** a quick choice of many animals at once in the screen of a group: the animals of a kind of the filter bar, or the calves of the nursing mothers */
enum class PickChip(private val filter: CowFilter?) {
    CALVES(CowFilter.CALF),
    BREEDING_CALVES(CowFilter.BREEDING_CALF),
    HEIFERS(CowFilter.HEIFER),
    FIRST_COWS(CowFilter.FIRST_COW),
    EMPTY_COWS(CowFilter.EMPTY_COW),
    PREGNANT(CowFilter.PREGNANT),
    NURSING(CowFilter.NURSING),
    //the calves that the nursing mothers raise (chosen with the mothers, or without them)
    NURSING_CALVES(null),
    BULLS(CowFilter.BULL),
    STEERS(CowFilter.STEER);

    val labelRes: Int get() = filter?.labelRes ?: R.string.group_pick_nursing_calves

    /** the animals of [herd] that this choice takes */
    fun of(herd: List<Cow>): List<Cow> =
        if (filter != null) herd.filter { filter.matches(it) }
        else GroupRules.calvesOf(herd, herd.filter { it.isNursing }.mapNotNull { it.id }.toSet())
}

/** what a save of the screen of a group changes: who joins, who leaves, and the calves that would be separated from their mothers */
class GroupPlan(val join: List<Cow>, val leave: List<Cow>, val fromOtherGroup: Int, val calvesToJoin: List<Cow>, val calvesToLeave: List<Cow>)

/**
 * The choice of the animals of a group on its screen. an animal is chosen when it is a member already, or a quick choice that is on takes it; what the user
 * set by hand on an animal wins over both (so an animal that was taken out does not come back when another quick choice is added).
 * [animals] are the living animals, [members] the ids of the animals that are in the group now
 */
class GroupSelection(val animals: List<Cow>, private val members: Set<Int>) {

    private val chips = LinkedHashSet<PickChip>()
    private val byHand = HashMap<Int, Boolean>()

    //the animals that the quick choices take now
    private var picked: Set<Int> = emptySet()

    fun isOn(chip: PickChip): Boolean = chip in chips

    fun toggle(chip: PickChip) {
        if (!chips.remove(chip)) chips.add(chip)
        picked = chips.flatMap { it.of(animals) }.mapNotNull { it.id }.toSet()
    }

    fun isChosen(cow: Cow): Boolean {
        val id = cow.id ?: return false
        return byHand[id] ?: (id in members || id in picked)
    }

    /** a tap on an animal */
    fun toggle(cow: Cow) {
        val id = cow.id ?: return
        byHand[id] = !isChosen(cow)
    }

    fun chosen(): List<Cow> = animals.filter { isChosen(it) }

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
