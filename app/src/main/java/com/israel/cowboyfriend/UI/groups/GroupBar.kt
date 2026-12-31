package com.israel.cowboyfriend.UI.groups

import android.graphics.Paint
import android.graphics.drawable.Drawable
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Replacement
import com.israel.cowboyfriend.UI.GroupChoice
import com.israel.cowboyfriend.UI.MenuRow
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The part of the filter bar that deals with the groups: the rows of the menu of the segment "groups" (every group, "no group", "new group", the
 * history of the groups and the undo of the last change), and the strip under the bar that opens the card
 * of the chosen group
 */
class GroupBar(private val fragment: Fragment, root: View) {

    private val model = ViewModelProvider(fragment.requireActivity())[MyViewModelSupbase::class.java]
    private val strip: View? = root.findViewById(R.id.llGroupStrip)
    private val stripText: TextView? = root.findViewById(R.id.tvGroupStrip)
    //what a tap on the line does, written as a link at its end
    private val stripLink: TextView? = root.findViewById<TextView>(R.id.tvGroupStripLink)?.apply { paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG }
    private var shown = false

    //"add a group" in the choices of the plus, and the veil that closes them
    private val plusRow: View? = root.findViewById(R.id.rowAddGroup)
    private val calvingRow: View? = root.findViewById(R.id.rowAddCalving)
    private val plusButton: View? = root.findViewById(R.id.fabAddGroup)
    private val plusVeil: View? = root.findViewById(R.id.vAddScrim)

    //what the bar does when a group is chosen, and when the chosen group does not exist any more
    private var select: () -> Unit = {}
    private var leave: () -> Unit = {}

    /** connects the bar: [onSelect] filters the list by the chosen group, [onLeave] goes back to the whole list */
    fun attach(onSelect: () -> Unit, onLeave: () -> Unit) {
        select = onSelect
        leave = onLeave
        bindPlus()
        val owner = fragment.viewLifecycleOwner
        model.groups.groups.observe(owner) { groups ->
            GroupChoice.known = groups.map { it.id }.toSet()
            val chosen = GroupChoice.id
            if (shown && !chosen.isNullOrEmpty() && chosen != GroupChoice.REPLACEMENT && chosen !in GroupChoice.known) leave() else if (shown) select()
        }
        //the number of the animals of the strip follows the list
        model._cowsDetails.observe(owner) { showStrip() }
        //a new group was saved, or animals moved into a group: the list shows it and its card opens
        fragment.requireActivity().supportFragmentManager.setFragmentResultListener(GroupEditDialogFragment.RESULT_SHOW, owner) { _, result ->
            val id = result.getString(GroupEditDialogFragment.ARG_GROUP_ID) ?: return@setFragmentResultListener
            GroupChoice.known = GroupChoice.known + id
            GroupChoice.id = id
            select()
            //the replacement heifers have no card of a group
            if (id != GroupChoice.REPLACEMENT) openCard(id)
        }
    }

    //a new group is made from the plus of the list, not from the menu of the groups
    private fun bindPlus() {
        //an app without a choice of a calving in the plus (add_only_animal)
        if (fragment.resources.getBoolean(R.bool.add_only_animal)) calvingRow?.visibility = View.GONE
        val open = View.OnClickListener {
            plusVeil?.performClick()
            openEdit(null)
        }
        plusRow?.setOnClickListener(open)
        plusButton?.setOnClickListener(open)
    }

    private fun animals(): Int = model._cowsDetails.value.orEmpty().count { GroupChoice.matches(it) }

    /** the rows of the menu: the groups with the number of their animals, and "no group"; [chosen] marks the one that is shown */
    fun rows(chosen: Boolean): List<MenuRow> {
        val cows = model._cowsDetails.value.orEmpty().filter { !it.isCorpse }
        val context = fragment.requireContext()
        val groups = model.groups.known()
        GroupChoice.known = groups.map { it.id }.toSet()
        val rows = groups.map { group ->
            MenuRow(group.name, cows.count { it.groupId == group.id }, group.color, chosen && GroupChoice.id == group.id) { choose(group.id) }
        }.toMutableList()
        //the replacement heifers, once some were chosen
        val candidates = cows.count { Replacement.isCandidate(it) }
        if (candidates > 0) {
            val replacement = chosen && GroupChoice.id == GroupChoice.REPLACEMENT
            rows.add(MenuRow(context.getString(R.string.group_replacement), candidates, null, replacement) { choose(GroupChoice.REPLACEMENT) })
        }
        if (groups.isNotEmpty()) {
            val without = cows.count { cow -> cow.groupId.let { it == null || it !in GroupChoice.known } }
            rows.add(MenuRow(context.getString(R.string.group_none), without, null, chosen && GroupChoice.id == GroupChoice.NONE) { choose(GroupChoice.NONE) })
        }
        //the history of all the groups (also of removed ones), once there was a group
        if (model.groups.everyGroup().isNotEmpty()) {
            rows.add(MenuRow(context.getString(R.string.group_history_menu), null, null, false) { openHistory() })
        }
        //the last change of the groups can be taken back from here too (also after its group was removed)
        if (model.groups.undo.value != null) {
            rows.add(MenuRow(context.getString(R.string.group_undo_menu), null, null, false) { GroupActions.undo(context, model) })
        }
        //no group yet: the menu says where one is made, and a tap only closes it
        if (rows.isEmpty()) rows.add(MenuRow(context.getString(R.string.group_empty_menu), null, null, false) {})
        model.groups.dbGetGroups()
        return rows
    }

    private fun choose(id: String) {
        GroupChoice.id = id
        select()
    }

    /** the strip is shown while the list is filtered by a group ([groupShown]) */
    fun show(groupShown: Boolean) {
        shown = groupShown
        showStrip()
    }

    private fun showStrip() {
        val row = strip ?: return
        val chosen = GroupChoice.id.takeIf { shown }
        val group = chosen?.let { model.groups.find(it) }
        val count = fragment.getString(R.string.group_count, animals())
        when {
            chosen == GroupChoice.REPLACEMENT ->
                showLine(row, listOf(fragment.getString(R.string.group_replacement), count), null, R.string.group_strip_card) { openReplacement() }
            //the animals without a group have no card: the line only says what the list shows
            chosen == GroupChoice.NONE -> showLine(row, listOf(fragment.getString(R.string.group_none), count), null, null, null)
            group != null -> {
                val area = model.map.knownPastures().firstOrNull { it.id == group.pastureId }?.name
                val parts = listOfNotNull(group.name, area?.let { fragment.getString(R.string.cow_pasture_card, it) }, count)
                val dot = com.israel.cowboyfriend.UI.helper.ChoiceChips.dot(row.context, group.color, DOT_DP)
                showLine(row, parts, dot, R.string.group_strip_card) { openCard(group.id) }
            }
            else -> row.visibility = View.GONE
        }
    }

    //the text of the line, its color dot, and the link with what it does (null: a line that only tells)
    private fun showLine(row: View, parts: List<String>, dot: Drawable?, link: Int?, onTap: (() -> Unit)?) {
        //the name is large, and what follows it is smaller
        stripText?.text = SpannableString(parts.joinToString(" · ")).apply {
            setSpan(RelativeSizeSpan(DETAILS_SIZE), parts.first().length, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        stripText?.setCompoundDrawablesRelativeWithIntrinsicBounds(dot, null, null, null)
        stripLink?.visibility = if (link == null) View.GONE else View.VISIBLE
        if (link != null) stripLink?.setText(link)
        row.setOnClickListener(onTap?.let { tap -> View.OnClickListener { tap() } })
        row.isClickable = onTap != null
        row.visibility = View.VISIBLE
    }

    //the screen of the replacement heifers is their card
    private fun openReplacement() {
        val manager = fragment.requireActivity().supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(GroupEditDialogFragment.TAG) != null) return
        ReplacementDialogFragment().show(manager, GroupEditDialogFragment.TAG)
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
        const val DETAILS_SIZE = 0.75f
        const val DOT_DP = 14
    }
}
