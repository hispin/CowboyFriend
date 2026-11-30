package com.israel.cowboyfriend.UI.groups

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.VoiceController
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.UI.events.TreatmentTarget
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.classes.GroupUndo
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The first step of a treatment of a group: who is treated. every animal of the group is marked, and the ones that were not treated are taken off (an
 * animal that grazes apart is noted). "continue" opens the form of a treatment; the saved treatment is one row for all the marked animals, so every card
 * shows it, and an animal that joins the group later does not get it. it can be taken back from the card of the group. its only argument is the id of the group
 */
class GroupTreatmentDialogFragment : DialogFragment() {

    /** the animals that the user took off; it stays when the screen is made again (the phone was turned) */
    class Choice : ViewModel() {
        val off = HashSet<Int>()
    }

    private lateinit var model: MyViewModelSupbase
    private lateinit var choice: Choice

    //the voice of the notes of the form (it must be made together with the screen)
    private val voice = VoiceController(this) { null }

    private val adapter = GroupAnimalsAdapter(selectable = true) { id ->
        if (!choice.off.remove(id)) choice.off.add(id)
        view?.let { refresh(it) }
    }

    private val groupId: String get() = arguments?.getString(ARG_GROUP_ID).orEmpty()

    private fun members(): List<Cow> = GroupRules.members(model._cowsDetails.value.orEmpty(), groupId)

    private fun chosen(): List<Cow> = members().filter { it.id !in choice.off }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_group_treatment, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        choice = ViewModelProvider(this)[Choice::class.java]
        voice.start()
        view.findViewById<View>(R.id.ibGroupTreatClose).setOnClickListener { dismiss() }
        view.findViewById<RecyclerView>(R.id.rvGroupTreat).apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = this@GroupTreatmentDialogFragment.adapter
            itemAnimator = null
        }
        view.findViewById<View>(R.id.btnGroupTreatAll).setOnClickListener {
            choice.off.clear()
            refresh(view)
        }
        view.findViewById<View>(R.id.btnGroupTreatNone).setOnClickListener {
            choice.off.addAll(members().mapNotNull { it.id })
            refresh(view)
        }
        view.findViewById<View>(R.id.btnGroupTreatNext).setOnClickListener { openForm() }
        model._cowsDetails.observe(viewLifecycleOwner) { refresh(view) }
        refresh(view)
        return view
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark).toDrawable())
        }
    }

    override fun onDestroyView() {
        voice.release()
        super.onDestroyView()
    }

    private fun refresh(view: View) {
        val group = model.groups.find(groupId)
        if (group == null) {
            view.post { if (isAdded) dismissAllowingStateLoss() }
            return
        }
        view.findViewById<TextView>(R.id.tvGroupTreatTitle).text = getString(R.string.group_treat_title, group.name)
        adapter.show(members().mapNotNull { rowOf(it, group) })
        view.findViewById<TextView>(R.id.btnGroupTreatNext).text = getString(R.string.group_treat_next, chosen().size)
    }

    private fun rowOf(cow: Cow, group: CowGroup): GroupAnimalsAdapter.Row? {
        val id = cow.id ?: return null
        val context = requireContext()
        val title = getString(R.string.card_cow_number, CowLabels.cowIdLabel(cow)) + " · " + CowLabels.typeLabel(context, cow.cowType)
        val note: CharSequence = if (GroupRules.isApart(cow, group)) GroupLine.textOf(context, cow, group, model, named = false) else ""
        return GroupAnimalsAdapter.Row(id, title, note, id !in choice.off)
    }

    //the form of the treatment, for the animals that are marked now
    private fun openForm() {
        val group = model.groups.find(groupId) ?: return
        val animals = chosen()
        if (animals.isEmpty()) {
            Toast.makeText(requireContext(), R.string.group_treat_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val title = getString(R.string.group_treat_form, getString(R.string.action_treatment), group.name, animals.size)
        val windows = CowEventDialogs(requireActivity(), model, dictate = { field -> voice.askText(getString(R.string.voice_prompt_comment), field) })
        windows.showTreatment(TreatmentTarget(title, emptyList()) { treatment -> save(group, animals, treatment) })
    }

    private fun save(group: CowGroup, animals: List<Cow>, treatment: Treatment) {
        if (!isAdded) return
        //the list may have been read again while the form was open: the animals of the list of now are the ones that are changed
        val current = animals.mapNotNull { cow -> cow.id?.let { model.weighings.cowOf(it) } }
        val first = current.firstOrNull() ?: return
        treatment.groupId = group.id
        model.dbAddTreatment(first, treatment, null, current.drop(1))
        val label = getString(R.string.group_did_treatment, EventLabels.treatmentTitle(requireContext(), treatment), current.size, group.name)
        model.groups.undo.value = GroupUndo(label, emptyList(), emptyList(), treatment.id)
        model.tours.dbLoadTourState()
        Toast.makeText(requireContext(), getString(R.string.group_treat_saved, current.size), Toast.LENGTH_SHORT).show()
        dismissAllowingStateLoss()
    }

    companion object {
        const val TAG = "GroupTreatmentDialogFragment"
        private const val ARG_GROUP_ID = "groupId"

        fun newInstance(groupId: String) = GroupTreatmentDialogFragment().apply { arguments = Bundle().apply { putString(ARG_GROUP_ID, groupId) } }
    }
}
