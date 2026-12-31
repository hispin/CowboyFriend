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
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.GroupChoice
import com.israel.cowboyfriend.UI.ewe.EweName
import com.israel.cowboyfriend.UI.helper.KeyboardKeys
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Replacement
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MotherNames
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

//what was chosen and typed, kept while the screen is built again
class ReplacementDraft : ViewModel() {
    var selection: GroupSelection? = null
    var search = ""
}

/**
 * The screen of the replacement heifers ([Replacement]): the screen of a group without a name, an area or a color. on one side the female calves that are
 * not weaned, each with a "+", and on the other the chosen ones. there is one such list for the farm, so opening it again edits it
 */
class ReplacementDialogFragment : DialogFragment() {

    private lateinit var model: MyViewModelSupbase
    private lateinit var draft: ReplacementDraft
    private val freeAdapter = GroupPickAdapter(adds = true, onMove = { add(it) }, onOpen = { openCard(it) })
    private val chosenAdapter = GroupPickAdapter(adds = false, onMove = { remove(it) }, onOpen = { openCard(it) })

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_group_edit, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        draft = ViewModelProvider(this)[ReplacementDraft::class.java]
        if (draft.selection == null) draft.selection = start()
        view.findViewById<TextView>(R.id.tvGroupAddTitle).setText(R.string.replacement_add_title)
        view.findViewById<View>(R.id.ibGroupEditClose).setOnClickListener { close() }
        (requireDialog() as ComponentDialog).onBackPressedDispatcher.addCallback(viewLifecycleOwner) { close() }
        //what only a group with a name has
        for (id in ONLY_OF_A_GROUP) view.findViewById<View>(id).visibility = View.GONE
        GroupTypeLine.bind(view, GroupTypeLine.REPLACEMENT) { toRegularGroup() }
        for ((id, adapter) in listOf(R.id.rvGroupFree to freeAdapter, R.id.rvGroupChosen to chosenAdapter)) {
            val list = view.findViewById<RecyclerView>(id)
            list.layoutManager = LinearLayoutManager(requireContext())
            list.adapter = adapter
            list.itemAnimator = null
        }
        bindSearch(view)
        view.findViewById<View>(R.id.btnGroupSave).setOnClickListener { save() }
        showAnimals(view)
        return view
    }

    private fun herd(): List<Cow> = model._cowsDetails.value.orEmpty()

    private fun start(): GroupSelection {
        val calves = herd().filter { Replacement.canBe(it) }
        return GroupSelection(calves, calves.filter { it.candidate == true }.mapNotNull { it.id }.toSet())
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark).toDrawable())
            //the keyboard pushes the window up instead of covering the field
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
    }

    private fun bindSearch(view: View) {
        val etSearch = view.findViewById<EditText>(R.id.etGroupSearch)
        etSearch.setText(draft.search)
        etSearch.doAfterTextChanged {
            draft.search = it?.toString()?.trim().orEmpty()
            showAnimals()
        }
        //the key of the keyboard adds the calf when it is clear which one is meant, and closes the keyboard when there is nothing to add
        KeyboardKeys.ownDone(etSearch) {
            draft.selection?.run { meantBy(draft.search)?.takeIf { !isChosen(it) } }?.id?.let { add(it) } != null
        }
    }

    private fun showAnimals(root: View? = view) {
        val selection = draft.selection ?: return
        val found = selection.shown(null, draft.search)
        val free = found.filter { !selection.isChosen(it) }
        val chosen = selection.chosen()
        freeAdapter.show(free.mapNotNull { rowOf(it) })
        chosenAdapter.show(chosen.mapNotNull { rowOf(it) })
        if (root == null) return
        root.findViewById<TextView>(R.id.btnGroupSave).text = getString(R.string.group_save, chosen.size)
        root.findViewById<TextView>(R.id.tvGroupFreeTitle).text = getString(R.string.replacement_free, free.size)
        root.findViewById<TextView>(R.id.tvGroupChosenTitle).text = getString(R.string.replacement_chosen, chosen.size)
        root.findViewById<View>(R.id.tvGroupChosenEmpty).visibility = if (chosen.isEmpty()) View.VISIBLE else View.GONE
        root.findViewById<TextView>(R.id.tvGroupFreeEmpty).apply {
            visibility = if (free.isEmpty()) View.VISIBLE else View.GONE
            setText(when {
                selection.animals.isEmpty() -> R.string.replacement_empty
                draft.search.isNotEmpty() && found.isNotEmpty() -> R.string.group_found_chosen
                draft.search.isNotEmpty() -> R.string.replacement_not_found
                else -> R.string.group_all_chosen
            })
        }
    }

    //the number and the year, and under it the mother
    private fun rowOf(cow: Cow): GroupPickAdapter.Row? {
        val id = cow.id ?: return null
        val mother = (MotherNames.momOf(cow, herd()) as? Mom)?.let { EweName.of(requireContext(), it) } ?: cow.number_mom?.toString()
        val note = mother?.let { getString(R.string.replacement_mother, it) }.orEmpty()
        return GroupPickAdapter.Row(id, CowLabels.cowRowLabel(requireContext(), cow, withSign = false), note)
    }

    private fun add(id: Int) {
        val cow = draft.selection?.animals?.firstOrNull { it.id == id } ?: return
        draft.selection?.add(cow)
        //after a search there is place for the next number (the change of the text shows the list again)
        if (draft.search.isNotEmpty()) view?.findViewById<EditText>(R.id.etGroupSearch)?.setText("") else showAnimals()
        view?.findViewById<RecyclerView>(R.id.rvGroupChosen)?.scrollToPosition(0)
    }

    private fun remove(id: Int) {
        val cow = draft.selection?.animals?.firstOrNull { it.id == id } ?: return
        draft.selection?.setAll(listOf(cow), false)
        showAnimals()
    }

    private fun openCard(id: Int) = GroupActions.openAnimal(this, model, id)

    private fun toRegularGroup() = leaving {
        val manager = parentFragmentManager
        dismissAllowingStateLoss()
        GroupEditDialogFragment.newInstance().show(manager, GroupEditDialogFragment.TAG)
    }

    private fun close() = leaving { dismissAllowingStateLoss() }

    //what was chosen and not saved is not lost by a wrong tap
    private fun leaving(go: () -> Unit) {
        if (draft.selection?.isChanged() != true) return go()
        GroupDialogs.confirm(
            requireContext(), getString(R.string.group_leave_title), getString(R.string.group_leave_message), getString(R.string.group_leave_yes),
            getString(R.string.group_leave_no)
        ) { if (isAdded) go() }
    }

    private fun save() {
        val plan = draft.selection?.plan(GroupChoice.REPLACEMENT) ?: return
        //the list may have been read again since the screen was opened: the animals of the list of now are the ones that are changed
        fun current(cows: List<Cow>): List<Cow> = cows.mapNotNull { cow -> cow.id?.let { model.weighings.cowOf(it) } }
        if (plan.join.isNotEmpty() || plan.leave.isNotEmpty()) {
            model.groups.setReplacement(current(plan.join), current(plan.leave))
            Toast.makeText(requireContext(), R.string.replacement_saved, Toast.LENGTH_SHORT).show()
        }
        //the list shows them
        if (draft.selection?.chosen()?.isNotEmpty() == true) {
            val result = Bundle().apply { putString(GroupEditDialogFragment.ARG_GROUP_ID, GroupChoice.REPLACEMENT) }
            parentFragmentManager.setFragmentResult(GroupEditDialogFragment.RESULT_SHOW, result)
        }
        dismissAllowingStateLoss()
    }

    private companion object {
        val ONLY_OF_A_GROUP = listOf(
            R.id.llGroupNameRow, R.id.llGroupColor, R.id.btnGroupAddAll, R.id.btnGroupRemove
        )
    }
}
