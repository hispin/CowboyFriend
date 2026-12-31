package com.israel.cowboyfriend.UI.groups

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentDialog
import androidx.activity.addCallback
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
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
 * The screen of a group, for a new one and for editing one: at the top its few details (see [GroupForm]), under them two columns: the living
 * animals to choose from (those of the filter or of the number that is searched), each with a "+", and the chosen ones, which are always seen, each with a
 * "−". a tap on the animal itself opens its card. the save button has the number of the chosen animals; leaving without a save asks first.
 * a save that moves animals asks first. an existing group can also be removed here. its only argument is the id of the group (none for a new one)
 */
class GroupEditDialogFragment : DialogFragment() {

    private lateinit var model: MyViewModelSupbase
    private lateinit var draft: GroupDraft
    private var form: GroupForm? = null
    private var saveButton: TextView? = null

    //the voice of the name field (it must be made together with the screen)
    private val voice = VoiceController(this) { null }

    //the two columns: to choose from, and the chosen
    private val freeAdapter = GroupPickAdapter(adds = true, onMove = { add(it) }, onOpen = { openCard(it) })
    private val chosenAdapter = GroupPickAdapter(adds = false, onMove = { remove(it) }, onOpen = { openCard(it) })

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
        view.findViewById<View>(R.id.ibGroupEditClose).setOnClickListener { close() }
        (requireDialog() as ComponentDialog).onBackPressedDispatcher.addCallback(viewLifecycleOwner) { close() }

        for ((id, adapter) in listOf(R.id.rvGroupFree to freeAdapter, R.id.rvGroupChosen to chosenAdapter)) {
            val list = view.findViewById<RecyclerView>(id)
            list.layoutManager = LinearLayoutManager(requireContext())
            list.adapter = adapter
            list.itemAnimator = null
        }
        view.findViewById<View>(R.id.ivGroupNameMic).setOnClickListener {
            voice.askText(getString(R.string.group_name_voice), view.findViewById<EditText>(R.id.etGroupName))
        }
        form = GroupForm(view, draft, model, isNew = groupId == null, thisGroup = groupId) { showAnimals() }.also { it.bind() }
        //a new group may be a built-in one instead of one with a name
        if (groupId == null && resources.getBoolean(R.bool.group_has_replacement)) GroupTypeLine.bind(view, GroupTypeLine.REGULAR) { toReplacement() }

        saveButton = view.findViewById<TextView>(R.id.btnGroupSave).also { it.setOnClickListener { save() } }
        val removeButton = view.findViewById<View>(R.id.btnGroupRemove)
        removeButton.setOnClickListener { askRemove() }
        showButtons(removeButton, keyboard = false)
        //while the keyboard is open its place is for the columns: the buttons are back when it goes down
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            showButtons(removeButton, keyboard = insets.isVisible(WindowInsetsCompat.Type.ime()))
            insets
        }
        showAnimals(view)
        return view
    }

    private fun showButtons(removeButton: View, keyboard: Boolean) {
        saveButton?.visibility = if (keyboard) View.GONE else View.VISIBLE
        removeButton.visibility = if (keyboard || groupId == null) View.GONE else View.VISIBLE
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

    //the two columns, and the number of the chosen on the save button. a chosen animal is only in its own column
    private fun showAnimals(root: View? = view) {
        val selection = draft.selection ?: return
        val found = selection.shown(draft.filter, draft.search, draft.fromGroup)
        val free = found.filter { !selection.isChosen(it) }
        val chosen = selection.chosen()
        freeAdapter.show(free.mapNotNull { rowOf(it) })
        chosenAdapter.show(chosen.mapNotNull { rowOf(it) })
        form?.showAddAll(free)
        form?.showFree(free.size)
        saveButton?.text = getString(R.string.group_save, chosen.size)
        if (root == null) return
        root.findViewById<TextView>(R.id.tvGroupChosenTitle).text = getString(if (groupId == null) R.string.group_chosen_new else R.string.group_chosen, chosen.size)
        root.findViewById<View>(R.id.tvGroupChosenEmpty).visibility = if (chosen.isEmpty()) View.VISIBLE else View.GONE
        root.findViewById<TextView>(R.id.tvGroupFreeEmpty).apply {
            visibility = if (free.isEmpty()) View.VISIBLE else View.GONE
            setText(when {
                found.isEmpty() -> R.string.group_card_empty
                draft.search.isNotEmpty() -> R.string.group_found_chosen
                else -> R.string.group_all_chosen
            })
        }
    }

    private fun cowOf(id: Int): Cow? = draft.selection?.animals?.firstOrNull { it.id == id }

    //the number and the year, and the other group that the animal would leave
    private fun rowOf(cow: Cow): GroupPickAdapter.Row? {
        val id = cow.id ?: return null
        val other = model.groups.find(cow.groupId)?.takeIf { it.id != groupId }
        val note = if (other == null) "" else getString(R.string.group_animal_in, other.name)
        return GroupPickAdapter.Row(id, CowLabels.cowRowLabel(requireContext(), cow, withSign = false), note)
    }

    //"+": the animal goes to the head of the other column; after a search there is place for the next number
    private fun add(id: Int) {
        val cow = cowOf(id) ?: return
        if (draft.search.isNotEmpty()) {
            form?.addFound(cow)
        } else {
            draft.selection?.add(cow)
            showAnimals()
        }
        view?.findViewById<RecyclerView>(R.id.rvGroupChosen)?.scrollToPosition(0)
    }

    //"−": the animal is back among the ones to choose from
    private fun remove(id: Int) {
        val cow = cowOf(id) ?: return
        draft.selection?.setAll(listOf(cow), false)
        showAnimals()
    }

    private fun openCard(id: Int) = GroupActions.openAnimal(this, model, id)

    //the X and the back key: what was chosen and not saved is not lost by a wrong tap
    private fun close() {
        if (!isChanged()) return dismiss()
        GroupDialogs.confirm(
            requireContext(), getString(R.string.group_leave_title), getString(R.string.group_leave_message), getString(R.string.group_leave_yes),
            getString(R.string.group_leave_no)
        ) { if (isAdded) dismissAllowingStateLoss() }
    }

    private fun isChanged(): Boolean {
        val saved = group()
        return draft.name.trim() != saved?.name.orEmpty() || draft.pastureId != saved?.pastureId || (saved != null && draft.color != saved.color) ||
            draft.selection?.isChanged() == true
    }

    //the screen of the replacement heifers takes the place of this one
    private fun toReplacement() {
        fun go() {
            val manager = parentFragmentManager
            dismissAllowingStateLoss()
            ReplacementDialogFragment().show(manager, TAG)
        }
        if (!isChanged()) return go()
        GroupDialogs.confirm(
            requireContext(), getString(R.string.group_leave_title), getString(R.string.group_leave_message), getString(R.string.group_leave_yes),
            getString(R.string.group_leave_no)
        ) { if (isAdded) go() }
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
            //the name may be scrolled away
            form?.showDetails(true)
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
