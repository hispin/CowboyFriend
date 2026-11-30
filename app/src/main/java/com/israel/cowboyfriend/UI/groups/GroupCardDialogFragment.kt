package com.israel.cowboyfriend.UI.groups

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowHistoryDialogFragment
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupKind
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The card of a group, a screen of its own: its name, kind and grazing area, four numbers (the animals, the ones seen today, the ones with an open
 * problem and the pregnant ones; a tap on a number shows only those), the animals (a tap opens the history of one), and the buttons: the history of the
 * group (see [GroupHistoryDialogFragment]), a treatment of the
 * group (see [GroupTreatmentDialogFragment]), edit the group and its animals, move it to another grazing area or into another group, and take the last change back (see [GroupActions]). it follows the list of the
 * animals and the groups, and closes when the group was removed. it gets the id of the group, and whether the map opened it
 */
class GroupCardDialogFragment : DialogFragment() {

    //the numbers of the card, and which animals each one counts
    private enum class Stat(val viewId: Int, val labelRes: Int, val counts: (Cow) -> Boolean) {
        ALL(R.id.statGroupAll, R.string.group_stat_animals, { true }),
        SEEN(R.id.statGroupSeen, R.string.group_stat_seen, { CowIssues.isSeenToday(it) }),
        PROBLEMS(R.id.statGroupProblems, R.string.group_stat_problems, { it.hasHealthProblem() }),
        PREGNANT(R.id.statGroupPregnant, R.string.group_stat_pregnant, { PregnancyEvents.isPregnant(it) })
    }

    private lateinit var model: MyViewModelSupbase
    private var shown = Stat.ALL
    private val adapter = GroupAnimalsAdapter(selectable = false) { id -> openHistory(id) }

    private val groupId: String get() = arguments?.getString(ARG_GROUP_ID).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
        savedInstanceState?.getInt(STATE_STAT)?.let { shown = Stat.entries.getOrElse(it) { Stat.ALL } }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_STAT, shown.ordinal)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_group_card, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        view.findViewById<View>(R.id.ibGroupCardClose).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnGroupCardEdit).setOnClickListener {
            if (parentFragmentManager.findFragmentByTag(GroupEditDialogFragment.TAG) == null) {
                GroupEditDialogFragment.newInstance(groupId).show(parentFragmentManager, GroupEditDialogFragment.TAG)
            }
        }
        view.findViewById<RecyclerView>(R.id.rvGroupCard).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@GroupCardDialogFragment.adapter
        }
        for (stat in Stat.entries) {
            view.findViewById<View>(stat.viewId).setOnClickListener {
                shown = stat
                refresh(view)
            }
        }
        bindActions(view)
        model.groups.undo.observe(viewLifecycleOwner) { showUndo(view) }
        model.groups.groups.observe(viewLifecycleOwner) { refresh(view) }
        model._cowsDetails.observe(viewLifecycleOwner) { refresh(view) }
        refresh(view)
        return view
    }

    //the actions of the whole group
    private fun bindActions(view: View) {
        view.findViewById<View>(R.id.btnGroupCardHistory).setOnClickListener {
            if (parentFragmentManager.findFragmentByTag(GroupHistoryDialogFragment.TAG) == null) {
                GroupHistoryDialogFragment.newInstance(groupId).show(parentFragmentManager, GroupHistoryDialogFragment.TAG)
            }
        }
        view.findViewById<View>(R.id.btnGroupCardTreat).setOnClickListener {
            if (parentFragmentManager.findFragmentByTag(GroupTreatmentDialogFragment.TAG) == null) {
                GroupTreatmentDialogFragment.newInstance(groupId).show(parentFragmentManager, GroupTreatmentDialogFragment.TAG)
            }
        }
        view.findViewById<View>(R.id.btnGroupCardPasture).setOnClickListener {
            model.groups.find(groupId)?.let { GroupActions.movePasture(requireContext(), model, it) }
        }
        view.findViewById<View>(R.id.btnGroupCardMerge).setOnClickListener {
            model.groups.find(groupId)?.let { group -> GroupActions.merge(requireContext(), model, group) { showGroup(it) } }
        }
        view.findViewById<View>(R.id.btnGroupCardUndo).setOnClickListener { GroupActions.undo(requireContext(), model) }
    }

    //the animals moved into another group: this card shows it, and the list behind it is filtered by it
    private fun showGroup(id: String) {
        if (!isAdded) return
        requireArguments().putString(ARG_GROUP_ID, id)
        shown = Stat.ALL
        //a card that was opened from the map only shows the group: there is no list behind it to filter
        if (requireArguments().getBoolean(ARG_FROM_MAP)) return refresh(requireView())
        parentFragmentManager.setFragmentResult(GroupEditDialogFragment.RESULT_SHOW, Bundle().apply { putString(GroupEditDialogFragment.ARG_GROUP_ID, id) })
    }

    //the last change that can be taken back, in a line above the buttons
    private fun showUndo(view: View) {
        val action = model.groups.undo.value
        view.findViewById<TextView>(R.id.btnGroupCardUndo).apply {
            visibility = if (action == null) View.GONE else View.VISIBLE
            text = action?.let { getString(R.string.group_undo, it.label) }.orEmpty()
        }
    }

    //the screen covers the whole display; the window is brown, so the status bar blends with the header
    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark).toDrawable())
        }
    }

    private fun refresh(view: View) {
        val group = model.groups.find(groupId)
        if (group == null) {
            //the group was removed (or never reached this phone): there is nothing to show
            view.post { if (isAdded) dismissAllowingStateLoss() }
            return
        }
        showHeader(view, group)
        val members = GroupRules.members(model._cowsDetails.value.orEmpty(), group.id)
        for (stat in Stat.entries) {
            val tile = view.findViewById<View>(stat.viewId)
            tile.findViewById<TextView>(R.id.tvStatLabel).setText(stat.labelRes)
            tile.findViewById<TextView>(R.id.tvStatValue).text = members.count(stat.counts).toString()
            tile.findViewById<TextView>(R.id.tvStatNote).visibility = View.GONE
            //the number whose animals are listed is bright, the others are faded
            tile.alpha = if (stat == shown) 1f else FADED
        }
        view.findViewById<View>(R.id.btnGroupCardTreat).visibility = if (members.isEmpty()) View.GONE else View.VISIBLE
        //another group to move into exists only when there is more than one, and there is something to move
        view.findViewById<View>(R.id.btnGroupCardMerge).visibility =
            if (members.isNotEmpty() && model.groups.known().size > 1) View.VISIBLE else View.GONE
        val listed = members.filter(shown.counts)
        adapter.show(listed.mapNotNull { rowOf(it, group) })
        view.findViewById<View>(R.id.tvGroupCardEmpty).visibility = if (listed.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun showHeader(view: View, group: CowGroup) {
        view.findViewById<TextView>(R.id.tvGroupCardTitle).apply {
            text = group.name
            setCompoundDrawablesRelativeWithIntrinsicBounds(ChoiceChips.dot(context, group.color, DOT_DP), null, null, null)
        }
        val kind = getString(kindLabel(GroupKind.fromStored(group.kind)))
        val season = group.season?.takeIf { group.kind == GroupKind.CALVING.stored }
        view.findViewById<TextView>(R.id.tvGroupCardKind).text =
            if (season == null) kind else getString(R.string.group_card_season, kind, season)
        val area = model.map.knownPastures().firstOrNull { it.id == group.pastureId }?.name
        view.findViewById<TextView>(R.id.tvGroupCardPasture).text =
            if (area == null) getString(R.string.group_card_no_pasture) else getString(R.string.group_card_pasture, area)
    }

    //the number and the type of a member, and under them its own area when it is apart from the group
    private fun rowOf(cow: Cow, group: CowGroup): GroupAnimalsAdapter.Row? {
        val id = cow.id ?: return null
        val context = requireContext()
        val title = listOf(
            getString(R.string.card_cow_number, CowLabels.cowIdLabel(cow)), CowLabels.typeLabel(context, cow.cowType)
        ).joinToString(" · ")
        val note: CharSequence = if (GroupRules.isApart(cow, group)) GroupLine.textOf(context, cow, group, model, named = false) else ""
        return GroupAnimalsAdapter.Row(id, title, note)
    }

    private fun openHistory(cowId: Int) {
        if (parentFragmentManager.findFragmentByTag(HISTORY_TAG) != null) return
        CowHistoryDialogFragment.newInstance(cowId).show(parentFragmentManager, HISTORY_TAG)
    }

    companion object {
        const val TAG = "GroupCardDialogFragment"
        private const val HISTORY_TAG = "CowHistoryDialogFragment"
        private const val ARG_GROUP_ID = "groupId"
        private const val ARG_FROM_MAP = "fromMap"
        private const val STATE_STAT = "stat"
        private const val FADED = 0.55f
        private const val DOT_DP = 18

        fun kindLabel(kind: GroupKind): Int = when (kind) {
            GroupKind.HERD -> R.string.group_kind_herd
            GroupKind.CALVING -> R.string.group_kind_calving
            GroupKind.CALVES -> R.string.group_kind_calves
            GroupKind.TREATMENT -> R.string.group_kind_treatment
        }

        fun newInstance(groupId: String, fromMap: Boolean = false) = GroupCardDialogFragment().apply {
            arguments = Bundle().apply {
                putString(ARG_GROUP_ID, groupId)
                putBoolean(ARG_FROM_MAP, fromMap)
            }
        }
    }
}
