package com.israel.cowboyfriend.UI.groups

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.VoiceController
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupKind
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.util.UUID

/**
 * The screen of a group, for a new one and for editing one: at the top its details (see [GroupForm]), under them every living animal with a mark whether
 * it is in the group (the members are marked, a quick choice marks many, a tap changes one), and the save button with the number of the chosen animals.
 * a save that moves animals asks first. an existing group can also be removed here. its only argument is the id of the group (none for a new one)
 */
class GroupEditDialogFragment : DialogFragment() {

    private lateinit var model: MyViewModelSupbase
    private lateinit var draft: GroupDraft
    private var form: GroupForm? = null
    private var saveButton: TextView? = null

    //the voice of the name field (it must be made together with the screen)
    private val voice = VoiceController(this) { null }

    private val adapter = GroupAnimalsAdapter(selectable = true) { id -> tap(id) }

    private val groupId: String? get() = arguments?.getString(ARG_GROUP_ID)

    //the group that is edited, null for a new one
    private fun group(): CowGroup? = model.groups.find(groupId)

    private fun herd(): List<Cow> = model._cowsDetails.value.orEmpty().filter { !it.isCorpse }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_group_edit, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        draft = ViewModelProvider(this)[GroupDraft::class.java]
        if (!draft.started) startDraft()
        voice.start()
        view.findViewById<TextView>(R.id.tvGroupEditTitle).setText(if (groupId == null) R.string.group_new_title else R.string.group_edit_title)
        view.findViewById<View>(R.id.ibGroupEditClose).setOnClickListener { dismiss() }

        //the details are the first part of the list, so the whole screen scrolls
        val list = view.findViewById<RecyclerView>(R.id.rvGroupEdit)
        //the list gets its layout first: a view that is made for it needs it already
        list.layoutManager = LinearLayoutManager(requireContext())
        val header = inflater.inflate(R.layout.item_group_form, list, false)
        header.findViewById<View>(R.id.ivGroupNameMic).setOnClickListener {
            voice.askText(getString(R.string.group_name_voice), header.findViewById<EditText>(R.id.etGroupName))
        }
        list.adapter = ConcatAdapter(OneViewAdapter(header), adapter)
        list.itemAnimator = null
        form = GroupForm(header, draft, model) { showAnimals() }.also { it.bind() }

        saveButton = view.findViewById<TextView>(R.id.btnGroupSave).also { it.setOnClickListener { save() } }
        view.findViewById<View>(R.id.btnGroupRemove).apply {
            visibility = if (groupId == null) View.GONE else View.VISIBLE
            setOnClickListener { askRemove() }
        }
        showAnimals()
        return view
    }

    //the draft starts from the group, or empty with the first color that no group has
    private fun startDraft() {
        val group = group()
        val used = model.groups.known().map { it.color }
        draft.name = group?.name.orEmpty()
        draft.kind = group?.kind ?: GroupKind.HERD.stored
        draft.color = group?.color ?: Pasture.COLORS.firstOrNull { it !in used } ?: Pasture.DEFAULT_COLOR
        draft.pastureId = group?.pastureId
        draft.season = group?.season
        val members = if (group == null) emptyList() else GroupRules.members(herd(), group.id)
        draft.selection = GroupSelection(herd(), members.mapNotNull { it.id }.toSet())
        draft.started = true
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark).toDrawable())
            //the keyboard pushes the window up instead of covering the field (the same way as the other windows of the app)
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    override fun onDestroyView() {
        voice.release()
        form = null
        saveButton = null
        super.onDestroyView()
    }

    //the animals (the search keeps those whose number starts with what was typed), and the numbers of the chosen ones
    private fun showAnimals() {
        val selection = draft.selection ?: return
        //the animals of the choice are the ones the screen was opened with
        val shown = herdOfChoice().filter { draft.search.isEmpty() || it.number?.toString()?.startsWith(draft.search) == true }
        adapter.show(shown.mapNotNull { rowOf(it, selection) })
        val count = selection.chosen().size
        form?.showCount(count)
        saveButton?.text = getString(R.string.group_save, count)
    }

    private fun herdOfChoice(): List<Cow> = draft.selection?.animals.orEmpty()

    private fun rowOf(cow: Cow, selection: GroupSelection): GroupAnimalsAdapter.Row? {
        val id = cow.id ?: return null
        val title = getString(R.string.card_cow_number, CowLabels.cowIdLabel(cow)) + " · " + CowLabels.typeLabel(requireContext(), cow.cowType)
        val other = model.groups.find(cow.groupId)?.takeIf { it.id != groupId }
        val note = if (other == null) "" else getString(R.string.group_animal_in, other.name)
        return GroupAnimalsAdapter.Row(id, title, note, selection.isChosen(cow))
    }

    private fun tap(id: Int) {
        val cow = herdOfChoice().firstOrNull { it.id == id } ?: return
        draft.selection?.toggle(cow)
        showAnimals()
    }

    // ----- the save -----

    private fun save() {
        val name = draft.name.trim()
        val error = when {
            name.isEmpty() -> R.string.group_name_required
            GroupRules.nameTaken(model.groups.known(), name, groupId) -> R.string.group_name_taken
            else -> null
        }
        if (error != null) {
            Toast.makeText(requireContext(), error, Toast.LENGTH_SHORT).show()
            return
        }
        val group = CowGroup(
            id = groupId ?: UUID.randomUUID().toString(), name = name, kind = draft.kind, color = draft.color,
            pastureId = draft.pastureId, season = draft.season.takeIf { draft.kind == GroupKind.CALVING.stored }
        )
        val plan = draft.selection?.plan(group.id) ?: return
        val apart = apartAfter(group, plan)
        if (plan.join.isEmpty() && plan.leave.isEmpty() && apart == 0) {
            apply(group, emptyList(), emptyList(), bringApart = false)
            return
        }
        askMoves(group, plan, apart)
    }

    //how many members that stay graze apart from the group, when its area changes to another area
    private fun apartAfter(group: CowGroup, plan: GroupPlan): Int {
        val old = group() ?: return 0
        if (group.pastureId == null || group.pastureId == old.pastureId) return 0
        return GroupRules.members(herd(), old.id).count { member ->
            plan.leave.none { it.id == member.id } && GroupRules.isApart(member, old) && member.pastureId != group.pastureId
        }
    }

    //what is going to happen, whether the calves go with their mothers, and whether the animals that are apart come to the new area
    private fun askMoves(group: CowGroup, plan: GroupPlan, apart: Int) {
        val lines = listOfNotNull(
            plan.join.size.takeIf { it > 0 }?.let { getString(R.string.group_confirm_join, it) },
            plan.leave.size.takeIf { it > 0 }?.let { getString(R.string.group_confirm_leave, it) },
            plan.fromOtherGroup.takeIf { it > 0 }?.let { getString(R.string.group_confirm_moved, it) }
        )
        val calves = plan.calvesToJoin.size + plan.calvesToLeave.size
        val checks = listOf(
            GroupCheck(getString(R.string.group_confirm_calves, calves), true) { calves > 0 },
            GroupCheck(getString(R.string.group_apart_check, apart), false) { apart > 0 }
        )
        val question = GroupQuestion(
            getString(R.string.group_confirm_title), getString(R.string.group_confirm_yes), lines.joinToString("\n"), checks = checks
        )
        GroupDialogs.show(requireContext(), question) { _, checked ->
            val join = plan.join + if (checked[0]) plan.calvesToJoin else emptyList()
            val leave = plan.leave + if (checked[0]) plan.calvesToLeave else emptyList()
            apply(group, join, leave, bringApart = checked[1])
            true
        }
    }

    private fun apply(group: CowGroup, join: List<Cow>, leave: List<Cow>, bringApart: Boolean) {
        if (!isAdded) return
        val isNew = groupId == null
        //the list may have been read again since the screen was opened: the animals of the list of now are the ones that are changed
        fun current(cows: List<Cow>): List<Cow> = cows.mapNotNull { cow -> cow.id?.let { model.weighings.cowOf(it) } }
        val label = getString(if (isNew) R.string.group_did_created else R.string.group_did_saved, group.name)
        model.groups.save(group, current(join), current(leave), label, bringApart)
        Toast.makeText(requireContext(), R.string.group_saved, Toast.LENGTH_SHORT).show()
        //the list shows the new group and opens its card
        if (isNew) parentFragmentManager.setFragmentResult(RESULT_SHOW, Bundle().apply { putString(ARG_GROUP_ID, group.id) })
        dismissAllowingStateLoss()
    }

    private fun askRemove() {
        val group = group() ?: return
        GroupDialogs.confirm(
            requireContext(), getString(R.string.group_remove_title, group.name), getString(R.string.group_remove_message), getString(R.string.group_remove_yes)
        ) {
            if (!isAdded) return@confirm
            model.groups.archive(group, getString(R.string.group_did_removed, group.name))
            Toast.makeText(requireContext(), R.string.group_removed, Toast.LENGTH_SHORT).show()
            dismissAllowingStateLoss()
        }
    }

    //one fixed view as a part of a list (the details above the animals)
    private class OneViewAdapter(private val view: View) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun getItemCount(): Int = 1

        //the list makes the holder once and keeps it (there is one item of its kind), so the same view is never put in two holders
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder = object : RecyclerView.ViewHolder(view) {}

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
    }

    companion object {
        const val TAG = "GroupEditDialogFragment"
        //a result that asks the list to show a group (a new one, or the one that animals moved into) and to open its card
        const val RESULT_SHOW = "showGroup"
        const val ARG_GROUP_ID = "groupId"

        /** the screen of the group with this id, or of a new group */
        fun newInstance(groupId: String? = null) = GroupEditDialogFragment().apply {
            arguments = Bundle().apply { putString(ARG_GROUP_ID, groupId) }
        }
    }
}
