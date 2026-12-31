package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The group and the grazing area in the form of the details: two lines that open a list. another group moves the area along ([GroupRules.areaAfterMove]), and
 * in a group with an area "with the group" means that the animal is not apart from it. a line without anything to choose is not shown
 */
class EwePlaceRows(private val activity: FragmentActivity, private val model: MyViewModelSupbase, private val view: View, private val animal: Cow) {

    private val groups: List<CowGroup> = model.groups.known()
    private var groupId: String? = animal.groupId
    private var pastureId: String? = animal.pastureId

    private fun groupOf(id: String?): CowGroup? = groups.firstOrNull { it.id == id }

    fun bind(saved: Bundle?) {
        if (saved != null) {
            groupId = saved.getString(STATE_GROUP)
            pastureId = saved.getString(STATE_PASTURE)
        }
        view.findViewById<View>(R.id.tvDetailsGroup).setOnClickListener { pickGroup() }
        view.findViewById<View>(R.id.tvDetailsPasture).setOnClickListener { pickPasture() }
        draw()
    }

    fun save(out: Bundle) {
        out.putString(STATE_GROUP, groupId)
        out.putString(STATE_PASTURE, pastureId)
    }

    private fun pickGroup() = EwePicker.show(
        activity, model, activity.getString(R.string.details_group),
        (listOf<CowGroup?>(null) + groups).map { group ->
            EwePicker.Row(group?.name ?: activity.getString(R.string.group_none)) {
                groupId = group?.id
                //back to the first group brings the first area back
                pastureId = if (groupId == animal.groupId) animal.pastureId else GroupRules.areaAfterMove(animal.pastureId, groupOf(animal.groupId), group)
                draw()
            }
        }
    )

    private fun areas() = model.map.knownPastures().filter { !it.archived }

    //no area of its own: where the group is, or nowhere
    private fun followText(): String {
        val shared = areas().firstOrNull { it.id == groupOf(groupId)?.pastureId } ?: return activity.getString(R.string.cow_pasture_none)
        return activity.getString(R.string.group_follow, shared.name)
    }

    private fun pickPasture() {
        val shared = groupOf(groupId)?.pastureId
        val rows = listOf<Pair<String?, String>>(null to followText()) + areas().filter { it.id != shared }.map { it.id to it.name }
        EwePicker.show(activity, model, activity.getString(R.string.cow_pasture_label), rows.map { (id, name) ->
            EwePicker.Row(name) {
                pastureId = id
                draw()
            }
        })
    }

    private fun draw() {
        val group = groupId
        val own = pastureId
        view.findViewById<TextView>(R.id.tvDetailsGroup).text =
            if (group == null) activity.getString(R.string.group_none) else groupOf(group)?.name ?: activity.getString(R.string.group_unknown)
        view.findViewById<TextView>(R.id.tvDetailsPasture).text =
            if (own == null) followText() else areas().firstOrNull { it.id == own }?.name ?: activity.getString(R.string.cow_pasture_unknown)
        view.findViewById<View>(R.id.llDetailsGroup).visibility = if (groups.isEmpty() && group == null) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.llDetailsPasture).visibility = if (areas().isEmpty() && own == null) View.GONE else View.VISIBLE
    }

    /** saves what was changed for [saved] (the animal as it is in the list now). the lambs of a ewe that changed her group move with her only when the user says so */
    fun applyTo(saved: Cow) {
        val newGroup = groupId != saved.groupId
        if (!newGroup && pastureId == saved.pastureId) return
        model.groups.place(saved, groupId, pastureId)
        val lambs = if (newGroup) GroupRules.calvesOf(model.cowsDetails.orEmpty(), setOfNotNull(saved.id)).filter { it.groupId != groupId } else emptyList()
        if (lambs.isEmpty()) return
        val target = groupOf(groupId)
        EwePicker.ask(
            activity, model, activity.getString(R.string.group_calves_title), activity.getString(R.string.group_calves_message, lambs.joinToString(", ") { EweName.of(activity, it) }),
            activity.getString(R.string.group_calves_yes), serious = false
        ) { lambs.forEach { model.groups.move(it, target) } }
    }

    private companion object {
        const val STATE_GROUP = "group"
        const val STATE_PASTURE = "pasture"
    }
}
