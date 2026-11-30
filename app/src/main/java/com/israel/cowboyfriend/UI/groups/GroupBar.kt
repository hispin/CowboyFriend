package com.israel.cowboyfriend.UI.groups

import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.GroupChoice
import com.israel.cowboyfriend.UI.MenuRow
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The part of the filter bar that deals with the groups: the rows of the menu of the segment "groups" (every group, "no group", "new group", the
 * history of the groups and the undo of the last change), the name of the chosen group on the segment, and the strip under the bar that opens the card
 * of the chosen group
 */
class GroupBar(private val fragment: Fragment, root: View) {

    private val model = ViewModelProvider(fragment.requireActivity())[MyViewModelSupbase::class.java]
    private val strip: TextView? = root.findViewById(R.id.tvGroupStrip)
    private var shown = false

    //what the bar does when a group is chosen, and when the chosen group does not exist any more
    private var select: () -> Unit = {}
    private var leave: () -> Unit = {}

    /** connects the bar: [onSelect] filters the list by the chosen group, [onLeave] goes back to the whole list */
    fun attach(onSelect: () -> Unit, onLeave: () -> Unit) {
        select = onSelect
        leave = onLeave
        val owner = fragment.viewLifecycleOwner
        model.groups.groups.observe(owner) { groups ->
            GroupChoice.known = groups.map { it.id }.toSet()
            val chosen = GroupChoice.id
            if (shown && !chosen.isNullOrEmpty() && chosen !in GroupChoice.known) leave() else if (shown) select()
        }
        //the number of the animals of the strip follows the list
        model._cowsDetails.observe(owner) { showStrip() }
        //a new group was saved, or animals moved into a group: the list shows it and its card opens
        fragment.requireActivity().supportFragmentManager.setFragmentResultListener(GroupEditDialogFragment.RESULT_SHOW, owner) { _, result ->
            val id = result.getString(GroupEditDialogFragment.ARG_GROUP_ID) ?: return@setFragmentResultListener
            GroupChoice.known = GroupChoice.known + id
            GroupChoice.id = id
            select()
            openCard(id)
        }
    }

    private fun animals(): Int = model._cowsDetails.value.orEmpty().count { GroupChoice.matches(it) }

    /** the rows of the menu: the groups with the number of their animals, "no group" and "new group"; [chosen] marks the one that is shown */
    fun rows(chosen: Boolean): List<MenuRow> {
        val cows = model._cowsDetails.value.orEmpty().filter { !it.isCorpse }
        val context = fragment.requireContext()
        val groups = model.groups.known()
        GroupChoice.known = groups.map { it.id }.toSet()
        val rows = groups.map { group ->
            MenuRow(group.name, cows.count { it.groupId == group.id }, group.color, chosen && GroupChoice.id == group.id) { choose(group.id) }
        }.toMutableList()
        if (groups.isNotEmpty()) {
            val without = cows.count { cow -> cow.groupId.let { it == null || it !in GroupChoice.known } }
            rows.add(MenuRow(context.getString(R.string.group_none), without, null, chosen && GroupChoice.id == GroupChoice.NONE) { choose(GroupChoice.NONE) })
        }
        rows.add(MenuRow(context.getString(R.string.group_new), null, null, false) { openEdit(null) })
        //the history of all the groups (also of removed ones), once there was a group
        if (model.groups.everyGroup().isNotEmpty()) {
            rows.add(MenuRow(context.getString(R.string.group_history_menu), null, null, false) { openHistory() })
        }
        //the last change of the groups can be taken back from here too (also after its group was removed)
        if (model.groups.undo.value != null) {
            rows.add(MenuRow(context.getString(R.string.group_undo_menu), null, null, false) { GroupActions.undo(context, model) })
        }
        model.groups.dbGetGroups()
        return rows
    }

    private fun choose(id: String) {
        GroupChoice.id = id
        select()
    }

    /** the name of the chosen group, for its segment */
    fun title(): String? = when (val id = GroupChoice.id) {
        null -> null
        GroupChoice.NONE -> fragment.getString(R.string.group_none)
        else -> model.groups.find(id)?.name
    }

    /** the strip is shown while the list is filtered by a group ([groupShown]) */
    fun show(groupShown: Boolean) {
        shown = groupShown
        showStrip()
    }

    private fun showStrip() {
        val view = strip ?: return
        val group = if (shown) model.groups.find(GroupChoice.id) else null
        if (group == null) {
            view.visibility = View.GONE
            return
        }
        val area = model.map.knownPastures().firstOrNull { it.id == group.pastureId }?.name
        val parts = listOfNotNull(
            group.name,
            area?.let { fragment.getString(R.string.cow_pasture_card, it) },
            fragment.getString(R.string.group_count, animals())
        )
        view.text = fragment.getString(R.string.group_strip, parts.joinToString(" · "))
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(com.israel.cowboyfriend.UI.helper.ChoiceChips.dot(view.context, group.color, DOT_DP), null, null, null)
        view.setOnClickListener { openCard(group.id) }
        view.visibility = View.VISIBLE
    }

    private fun openCard(id: String) {
        val manager = fragment.requireActivity().supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(GroupCardDialogFragment.TAG) != null) return
        GroupCardDialogFragment.newInstance(id).show(manager, GroupCardDialogFragment.TAG)
    }

    private fun openHistory() {
        val manager = fragment.requireActivity().supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(GroupHistoryDialogFragment.TAG) != null) return
        GroupHistoryDialogFragment.newInstance().show(manager, GroupHistoryDialogFragment.TAG)
    }

    private fun openEdit(id: String?) {
        val manager = fragment.requireActivity().supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(GroupEditDialogFragment.TAG) != null) return
        GroupEditDialogFragment.newInstance(id).show(manager, GroupEditDialogFragment.TAG)
    }

    private companion object {
        const val DOT_DP = 14
    }
}
