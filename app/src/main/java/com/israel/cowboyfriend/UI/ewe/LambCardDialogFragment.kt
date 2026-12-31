package com.israel.cowboyfriend.UI.ewe

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.AnimalCardScreen
import com.israel.cowboyfriend.UI.events.WeighingDialogFragment
import com.israel.cowboyfriend.UI.events.WeighingHistoryDialogFragment
import com.israel.cowboyfriend.UI.ewe.EweFormDialogFragment.Companion.openEweForm
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.WEANED_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.viewmodel.MotherNames
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The card of a lamb and of a ram, shorter than the card of a ewe: is it still nursing, who is its mother, and does it grow well. it has four buttons (a weighing, the
 * weaning, a treatment, an event), "more", and its events. it opens from the list (see [AnimalCardScreen]) and from the card of its mother. a lamb that was
 * weaned here changes its stage and stays in the card, so the result is seen. a grown ram has no weaning and no mother in it
 */
class LambCardDialogFragment : DialogFragment() {

    private lateinit var model: MyViewModelSupbase
    private val fullDay = SimpleDateFormat("dd/MM/yy", Locale.US)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_lamb_card, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        view.findViewById<View>(R.id.btnEweFormClose).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnEweFormEdit).apply {
            visibility = View.VISIBLE
            setOnClickListener { open(EweDetailsDialogFragment()) }
        }
        view.findViewById<View>(R.id.btnLambAddWeighing).setOnClickListener { addWeighing() }
        view.findViewById<View>(R.id.btnLambWean).setOnClickListener { (lamb() as? Calf)?.let { askWean(it) } }
        view.findViewById<View>(R.id.btnLambAddTreatment).setOnClickListener { open(EweTreatmentDialogFragment()) }
        view.findViewById<View>(R.id.btnLambAddEvent).setOnClickListener { open(EweEventDialogFragment()) }
        view.findViewById<View>(R.id.btnLambNote).setOnClickListener { open(EweNoteDialogFragment()) }
        view.findViewById<View>(R.id.btnLambMore).setOnClickListener { lamb()?.let { EweMoreMenu(this, model).show(it) } }
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        //a change that is made here or that comes from the server draws the card again
        model._cowsDetails.observe(viewLifecycleOwner) { draw() }
        model.groups.groups.observe(viewLifecycleOwner) { draw() }
    }

    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(color(R.color.ww_saddle_dark)))
        }
        draw()
    }

    private fun lamb(): Cow? = model.weighings.cowOf(requireArguments().getInt(AnimalCardScreen.ARG_ANIMAL_ID))

    private fun open(form: EweFormDialogFragment) {
        lamb()?.let { openEweForm(it, form) }
    }

    //where weighing is common (card_has_weighing) it is the weighing window of the app, with voice and the weighings so far; else the form of the card
    private fun addWeighing() {
        if (!resources.getBoolean(R.bool.card_has_weighing)) return open(LambWeighingDialogFragment())
        lamb()?.let { openWeighingWindow(it) }
    }

    // ----- what is shown -----

    private fun draw() {
        val view = view ?: return
        val flock: List<Cow> = model.cowsDetails ?: return
        val lamb = lamb()
        //it is not in the list any more (deleted, or left the flock), or it was made a ewe by hand ("fix the stage"): she has her own card
        if (lamb == null || (lamb is Mom && lamb.weanedAt == null)) {
            if (flock.isNotEmpty()) dismissAllowingStateLoss()
            return
        }
        val mother = MotherNames.momOf(lamb, flock) as? Mom
        //a female that was weaned here is named by her new stage ("young ewe"), so the change is seen
        val name = if (lamb is Mom) EweName.withStage(requireContext(), lamb) else EweName.title(requireContext(), lamb)
        view.findViewById<TextView>(R.id.tvEweFormTitle).text = CowLabels.styleMomYear(name, color(R.color.ww_parchment_2))
        val group = model.groups.groups.value?.firstOrNull { it.id == lamb.groupId }?.let { getString(R.string.ewe_group, it.name) }
        val government = lamb.electronicTag?.trim()?.takeIf { it.isNotEmpty() }?.let { getString(R.string.ewe_government, it) }
        view.findViewById<TextView>(R.id.tvEweFormSubtitle).text = listOfNotNull(LambText.sexAndAge(requireContext(), lamb), government, group).joinToString("\n") //the group on a line of its own, like in the card of a ewe
        drawState(view.findViewById(R.id.tvLambState), lamb, mother)
        drawMother(view, lamb, mother, flock)
        //a lamb that is not marked gets its number in its details
        com.israel.cowboyfriend.UI.Unmarked.bindAdd(view, lamb) { open(EweDetailsDialogFragment()) }
        drawGrowth(view, lamb)
        view.findViewById<View>(R.id.llLambAdd).visibility = if (lamb.isCorpse) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.btnLambWean).visibility = if (lamb is Calf && !lamb.isWeaned()) View.VISIBLE else View.GONE
        drawEvents(view, lamb, mother)
        CardSeen.bind(view, lamb, model, requireActivity())
        val comment = lamb.comment?.trim().orEmpty()
        view.findViewById<TextView>(R.id.btnLambNote).apply {
            //"has a note" when there is one, like the tag of the list
            NoteButton.show(this, comment)
            visibility = if (lamb.isCorpse) View.GONE else View.VISIBLE
        }
        view.findViewById<View>(R.id.llLambNotes).visibility = if (comment.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvLambNotes).apply {
            text = comment
            if (!lamb.isCorpse) setOnClickListener { open(EweNoteDialogFragment()) }
        }
    }

    private fun isGrownRam(animal: Cow) = CowLabels.typeIndex(animal.cowType).let { it == CowLabels.TYPE_BULL || it == CowLabels.TYPE_STEER }

    private fun drawState(tag: TextView, lamb: Cow, mother: Mom?) {
        val female = CowLabels.genderIndex(lamb.gender) == 1
        val weanedAt = lamb.weanedAt
        val nursing = lamb is Calf && weanedAt == null && !lamb.isCorpse
        val text = when {
            lamb.isCorpse -> getString(if (female) R.string.ewe_state_dead else R.string.lamb_dead)
            isGrownRam(lamb) -> null
            //with what it is for, when it stayed young
            weanedAt != null -> listOfNotNull(
                getString(if (female) R.string.lamb_weaned_female else R.string.lamb_weaned, fullDay.format(Date(weanedAt))),
                com.israel.cowboyfriend.classes.WeanedFor.labelRes(lamb)?.let { getString(it) }
            ).joinToString(" · ")
            !nursing -> null
            //without a living mother in the list it is not known that it nurses, only that nobody recorded a weaning
            mother == null || mother.isCorpse -> getString(if (female) R.string.lamb_not_weaned_female else R.string.lamb_not_weaned)
            else -> getString(if (female) R.string.lamb_nursing_female else R.string.lamb_nursing)
        }?.let { state ->
            //a replacement heifer says so next to its state
            if (com.israel.cowboyfriend.classes.Replacement.isCandidate(lamb)) "$state · ${getString(R.string.replacement_tag)}" else state
        }
        tag.visibility = if (text == null) View.GONE else View.VISIBLE
        tag.text = text
        //it only tells, so it is plain text without the frame of a button
        tag.setPaddingRelative(0, tag.paddingTop, 0, tag.paddingBottom)
        tag.setTextColor(color(if (nursing) R.color.ewe_add else R.color.ww_ink))
    }

    private fun drawMother(view: View, lamb: Cow, mother: Mom?, flock: List<Cow>) {
        view.findViewById<View>(R.id.llLambMother).visibility = if (isGrownRam(lamb)) View.GONE else View.VISIBLE
        val known = mother?.let { EweName.title(requireContext(), it) } ?: lamb.number_mom?.let { getString(R.string.ewe_card_title, it.toString()) }
        view.findViewById<TextView>(R.id.tvLambMother).text = known ?: getString(R.string.lamb_mother_unknown)
        view.findViewById<View>(R.id.tvLambMotherArrow).visibility = if (mother == null) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.llLambMother).apply {
            setOnClickListener { mother?.let { openCard(it) } }
            isClickable = mother != null
        }
        //the lambs that were born with it, only when there are any
        val siblings = if (isGrownRam(lamb)) emptyList() else LambCard.siblings(lamb, mother, flock)
        view.findViewById<TextView>(R.id.tvLambSiblings).apply {
            visibility = if (siblings.isEmpty()) View.GONE else View.VISIBLE
            text = getString(R.string.lamb_siblings, siblings.joinToString(", ") { EweName.inList(requireContext(), it) })
        }
    }

    private fun drawGrowth(view: View, lamb: Cow) {
        val growth = LambCard.growth(lamb.weighings)
        val none = getString(R.string.ewe_none)
        //the gain of a day says something only while it grows, and a ram that was never weighed has no empty box
        val grown = isGrownRam(lamb)
        view.findViewById<View>(R.id.llLambGrowth).visibility = if (grown && lamb.weighings.isEmpty()) View.GONE else View.VISIBLE
        (view.findViewById<View>(R.id.tvLambGain).parent as View).visibility = if (grown) View.GONE else View.VISIBLE
        (view.findViewById<View>(R.id.tvLambBirthWeight).parent as View).visibility = if (grown && growth.birth == null) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvLambBirthWeight).text = growth.birth?.let { Weighings.kgText(it) } ?: none
        view.findViewById<TextView>(R.id.tvLambLastWeight).text = growth.last?.let { Weighings.kgText(it) } ?: none
        //the mark keeps the minus of a lost weight on the left of the number, also in Hebrew
        view.findViewById<TextView>(R.id.tvLambGain).text = growth.gramsPerDay?.let { "‎$it" } ?: none
    }

    private fun drawEvents(view: View, lamb: Cow, mother: Mom?) {
        val rows = EweOthers(this, view.findViewById(R.id.llLambEvents)) { open(EweItemDialogFragment.of(it)) }
        rows.draw(lamb, LambCard.events(lamb))
        //the birth is the last row: the day, the weight and how the lambing went, what is known of them
        val weighing: Weighing? = lamb.weighings.firstOrNull { it.kind == WeighingKind.BIRTH }
        val lambing = LambCard.lambing(lamb, mother)
        val day = lamb.created_at ?: weighing?.weighedAt ?: 0L
        if (day > 0) {
            val parts = listOfNotNull(
                getString(R.string.lamb_birth),
                weighing?.let { getString(R.string.lambing_kg, Weighings.kgText(it.weightKg)) },
                lambing?.let { getString(R.string.lamb_birth_went, LambText.howItWent(requireContext(), it.difficulty)) }
            )
            rows.add(day, parts.joinToString(" · "), onTap = weighing?.id?.let { { open(EweItemDialogFragment.of(it)) } })
        }
        view.findViewById<View>(R.id.tvLambNoEvents).visibility = if (rows.isEmpty) View.VISIBLE else View.GONE
    }

    // ----- the weaning -----

    private fun askWean(lamb: Calf) = com.israel.cowboyfriend.UI.WeanChoice.wean(requireActivity(), model, lamb)

    private fun color(id: Int): Int = ContextCompat.getColor(requireContext(), id)

    companion object {
        private const val CARD_TAG = "AnimalCard"

        /** all the weighings of [animal], above its card: a wrong one is deleted there */
        fun DialogFragment.openWeighings(animal: Cow) {
            val id = animal.id ?: return
            val manager = childFragmentManager
            if (manager.isStateSaved || manager.findFragmentByTag(WeighingHistoryDialogFragment.TAG) != null) return
            WeighingHistoryDialogFragment.newInstance(id).show(manager, WeighingHistoryDialogFragment.TAG)
        }

        /** the weighing window of the app (with voice), over the card of [animal] */
        fun DialogFragment.openWeighingWindow(animal: Cow) {
            val id = animal.id ?: return
            val manager = requireActivity().supportFragmentManager
            if (manager.isStateSaved || manager.findFragmentByTag(WeighingDialogFragment.TAG) != null) return
            WeighingDialogFragment.newInstance(id).show(manager, WeighingDialogFragment.TAG)
        }

        /**
         * opens the card of [animal] above this card (a lamb from its mother, a mother from her lamb). when this card was opened from that same animal it only
         * closes, so going back and forth between a ewe and her lamb does not pile up cards
         */
        fun DialogFragment.openCard(animal: Cow) {
            val id = animal.id ?: return
            if (parentFragment?.arguments?.getInt(AnimalCardScreen.ARG_ANIMAL_ID) == id) {
                dismiss()
                return
            }
            if (childFragmentManager.isStateSaved || childFragmentManager.findFragmentByTag(CARD_TAG) != null) return
            val card = if (animal is Mom) EweCardDialogFragment() else LambCardDialogFragment()
            card.arguments = Bundle().apply { putInt(AnimalCardScreen.ARG_ANIMAL_ID, id) }
            card.showNow(childFragmentManager, CARD_TAG)
        }
    }
}
