package com.israel.cowboyfriend.UI.groups

import android.content.Context
import android.view.View
import android.view.ViewGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.offline.CowGroupLink
import com.israel.cowboyfriend.offline.CowPasture
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * Where an animal belongs and where it is, in the screen of the added animal and in the edit window (section_pasture.xml): the chips of the group and the
 * chips of the grazing area. in a group with an area the first area chip is "with the group", and another area means that the animal is apart from it.
 * choosing another group moves the area along (see [GroupRules.areaAfterMove])
 */
class PlacePicker private constructor(private val root: View, private val model: MyViewModelSupbase, cow: Cow?) {

    private val context: Context = root.context
    private val groups: List<CowGroup> = model.groups.known()
    private val firstGroup: String? = cow?.groupId
    private val firstArea: String? = cow?.pastureId

    /** the chosen group, null for "no group" */
    var groupId: String? = firstGroup
        private set

    /** the chosen own area of the animal, null for "no area" or "with the group" */
    var pastureId: String? = firstArea
        private set

    private fun groupOf(id: String?): CowGroup? = groups.firstOrNull { it.id == id }

    private fun bindGroups() {
        val ids = ArrayList<String?>()
        val items = ArrayList<ChoiceChips.Item>()
        ids.add(null)
        items.add(ChoiceChips.Item(context.getString(R.string.group_none)))
        for (group in groups) {
            ids.add(group.id)
            items.add(ChoiceChips.Item(group.name, group.color))
        }
        //a group that was not read yet stays a choice, so a save does not take the animal out of it
        if (firstGroup != null && firstGroup !in ids) {
            ids.add(firstGroup)
            items.add(ChoiceChips.Item(context.getString(R.string.group_unknown)))
        }
        val chips = root.findViewById<ViewGroup>(R.id.cgGroup)
        ChoiceChips(chips, items, ids.indexOf(groupId), clearable = true) { chooseGroup(ids[it]) }
        val empty = ids.size == 1
        chips.visibility = if (empty) View.GONE else View.VISIBLE
        root.findViewById<View>(R.id.tvGroupEmpty).visibility = if (empty) View.VISIBLE else View.GONE
    }

    private fun chooseGroup(id: String?) {
        groupId = id
        //back to the first group brings the first area back
        pastureId = if (id == firstGroup) firstArea else GroupRules.areaAfterMove(firstArea, groupOf(firstGroup), groupOf(id))
        bindAreas()
    }

    private fun bindAreas() {
        val areas = model.map.knownPastures().filter { !it.archived }
        val shared = groupOf(groupId)?.pastureId
        val sharedName = areas.firstOrNull { it.id == shared }?.name
        val ids = ArrayList<String?>()
        val items = ArrayList<ChoiceChips.Item>()
        ids.add(null)
        items.add(ChoiceChips.Item(
            if (sharedName == null) context.getString(R.string.cow_pasture_none) else context.getString(R.string.group_follow, sharedName)
        ))
        //the area of the group is the first chip, so it is not offered twice
        for (area in areas.filter { it.id != shared }) {
            ids.add(area.id)
            items.add(ChoiceChips.Item(area.name, area.color))
        }
        val own = pastureId
        if (own != null && own != shared && own !in ids) {
            ids.add(own)
            items.add(ChoiceChips.Item(context.getString(R.string.cow_pasture_unknown)))
        }
        val chips = root.findViewById<ViewGroup>(R.id.cgPasture)
        ChoiceChips(chips, items, ids.indexOf(own).coerceAtLeast(0), clearable = true) { pastureId = ids[it] }
        val empty = ids.size == 1 && sharedName == null
        chips.visibility = if (empty) View.GONE else View.VISIBLE
        root.findViewById<View>(R.id.tvPastureEmpty).visibility = if (empty) View.VISIBLE else View.GONE
    }

    /**
     * the edit window was saved: what differs from what [cow] had is put on it and waits to be sent. when a mother changed her group and her calves are
     * not in it, the user is asked whether they move with her
     */
    fun applyTo(cow: Cow) {
        val newGroup = cow.groupId != groupId
        val newArea = cow.pastureId != pastureId
        cow.groupId = groupId
        cow.pastureId = pastureId
        if (newArea) CowPasture.enqueue(OfflineHub.db, cow)
        if (!newGroup) return
        CowGroupLink.enqueue(OfflineHub.db, cow)
        val id = cow.id ?: return
        val calves = GroupRules.calvesOf(model._cowsDetails.value.orEmpty(), setOf(id)).filter { it.groupId != groupId }
        if (calves.isNotEmpty()) GroupDialogs.askCalves(context, calves) { calves.forEach { calf -> model.groups.move(calf, groupOf(groupId)) } }
    }

    companion object {
        /** fills the section inside [root] for [cow] (null: a new animal) */
        fun bind(root: View, model: MyViewModelSupbase, cow: Cow? = null): PlacePicker =
            PlacePicker(root, model, cow).apply {
                bindGroups()
                bindAreas()
            }
    }
}
