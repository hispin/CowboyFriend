package com.israel.cowboyfriend.UI.ewe

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.chip.ChipGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.AnimalCardScreen
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.UI.ewe.EweFormDialogFragment.Companion.openEweForm
import com.israel.cowboyfriend.UI.ewe.LambCardDialogFragment.Companion.openCard
import com.israel.cowboyfriend.UI.ewe.LambCardDialogFragment.Companion.openWeighingWindow
import com.israel.cowboyfriend.UI.ewe.LambCardDialogFragment.Companion.openWeighings
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The card of a ewe, "like the paper cards of the past": her whole life in one screen that scrolls. who she is, her state now, the summary of her
 * lambings, four buttons that add to the card, the table of the lambings and all the other events. it opens from the list (see [AnimalCardScreen]).
 * four buttons add to it, "more" has what is rare, and an event opens with a tap. the card follows the list of the flock, so a change draws it again
 */
class EweCardDialogFragment : DialogFragment() {

    //a field that is made with the screen, so it can ask for the microphone
    private val dictation = CardDictation(this)
    //when a calving was asked for from this card, 0 when none
    private var calvingAskedAt = 0L

    private lateinit var model: MyViewModelSupbase

    private val fullDay = SimpleDateFormat("dd/MM/yy", Locale.US)
    private val month = SimpleDateFormat("MM/yy", Locale.US)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_card, container, false)
        model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]

        view.findViewById<View>(R.id.btnEweClose).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnEweEdit).setOnClickListener { open(EweDetailsDialogFragment()) }
        //the ewe is already known in what opens from the buttons, and a save comes back here
        view.findViewById<View>(R.id.btnEweAddLambing).setOnClickListener { addLambing() }
        view.findViewById<View>(R.id.btnEweAddCheck).setOnClickListener { open(EweCheckDialogFragment()) }
        view.findViewById<View>(R.id.btnEweAddTreatment).setOnClickListener { open(EweTreatmentDialogFragment()) }
        view.findViewById<View>(R.id.btnEweAddEvent).setOnClickListener { open(EweEventDialogFragment()) }
        view.findViewById<View>(R.id.btnEweNote).setOnClickListener { open(EweNoteDialogFragment()) }
        view.findViewById<View>(R.id.btnEweMore).setOnClickListener { ewe()?.let { EweMoreMenu(this, model).show(it) } }
        if (resources.getBoolean(R.bool.card_has_weighing)) showWeighingButton(view)
        calvingAskedAt = savedInstanceState?.getLong(STATE_CALVING_ASKED) ?: 0L
        return view
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        //a change that is made here or that comes from the server draws the card again (the groups are for the name of her group)
        model._cowsDetails.observe(viewLifecycleOwner) { draw() }
        model.groups.groups.observe(viewLifecycleOwner) { draw() }
    }

    override fun onStart() {
        super.onStart()
        //the whole screen; the window has the color of the header, so the status bar blends with it
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(color(R.color.ww_saddle_dark)))
        }
        draw()
    }

    private fun ewe(): Mom? = model.weighings.cowOf(requireArguments().getInt(AnimalCardScreen.ARG_ANIMAL_ID)) as? Mom

    private fun open(form: EweFormDialogFragment) {
        ewe()?.let { openEweForm(it, form) }
    }

    //one calf: live, dead or aborted is asked first, and a live one has the screen of the calf (with its photo and voice). more lambs: the screen of a lambing
    private fun addLambing() {
        if (!resources.getBoolean(R.bool.card_calving_single)) return open(LambingDialogFragment())
        val ewe = ewe() ?: return
        calvingAskedAt = System.currentTimeMillis()
        CowEventDialogs(requireActivity(), model, dictate = { field -> dictation.into(field) }).showCalvingChoice(ewe)
    }

    //after the calving that was asked for here is saved, its card opens (to see it, and to add to it)
    private fun openNewCalving(ewe: Mom) {
        if (calvingAskedAt == 0L) return
        //cattle, a live calf: the screen of the calving is open, and it opens the card itself
        if (requireActivity().supportFragmentManager.findFragmentByTag(CalfLambingDialogFragment.TAG) != null) {
            calvingAskedAt = 0L
            return
        }
        val saved = ewe.calvings.firstOrNull { (it.recordedAt ?: 0L) >= calvingAskedAt } ?: return
        calvingAskedAt = 0L
        open(LambingCardDialogFragment.of(saved))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_CALVING_ASKED, calvingAskedAt)
    }

    //a fifth button, so all five are smaller
    private fun showWeighingButton(view: View) {
        val weighing = view.findViewById<TextView>(R.id.btnEweAddWeighing)
        weighing.visibility = View.VISIBLE
        weighing.setOnClickListener { ewe()?.let { openWeighingWindow(it) } }
        val dp = resources.displayMetrics.density
        val row = weighing.parent as ViewGroup
        for (i in 0 until row.childCount) {
            val button = row.getChildAt(i) as TextView
            button.textSize = SMALL_BUTTON_SP
            button.minHeight = (SMALL_BUTTON_DP * dp).toInt()
            button.setPadding((2 * dp).toInt(), (4 * dp).toInt(), (2 * dp).toInt(), (4 * dp).toInt())
            if (i > 0) (button.layoutParams as ViewGroup.MarginLayoutParams).marginStart = (4 * dp).toInt()
        }
    }

    private fun draw() {
        val view = view ?: return
        val flock: List<Cow> = model.cowsDetails ?: return
        val ewe = ewe()
        if (ewe == null) {
            //she is not in the list any more (deleted, or left the flock), or she is not a ewe after an edit
            if (flock.isNotEmpty()) dismissAllowingStateLoss()
            return
        }
        drawHeader(view, ewe)
        //a ewe that is not marked gets her number in her details
        com.israel.cowboyfriend.UI.Unmarked.bindAdd(view, ewe) { open(EweDetailsDialogFragment()) }
        drawState(view.findViewById(R.id.cgEweState), ewe)
        drawSummary(view, EweCard.summary(ewe, flock))
        //nothing is added to a dead ewe
        view.findViewById<View>(R.id.llEweAdd).visibility = if (ewe.isCorpse) View.GONE else View.VISIBLE
        drawLambings(view, EweCard.lambings(ewe, flock))
        drawOthers(view, ewe)
        CardSeen.bind(view, ewe, model, requireActivity())
        openNewCalving(ewe)
        val comment = ewe.comment?.trim().orEmpty()
        view.findViewById<TextView>(R.id.btnEweNote).apply {
            //"has a note" when there is one, like the tag of the list
            NoteButton.show(this, comment)
            visibility = if (ewe.isCorpse) View.GONE else View.VISIBLE
        }
        view.findViewById<View>(R.id.llEweNotes).visibility = if (comment.isEmpty()) View.GONE else View.VISIBLE
        view.findViewById<TextView>(R.id.tvEweNotes).apply {
            text = comment
            //a tap changes the note
            if (!ewe.isCorpse) setOnClickListener { open(EweNoteDialogFragment()) }
        }
    }

    // ----- who she is, and her state now -----

    private fun drawHeader(view: View, ewe: Mom) {
        //the year of birth is next to the number, smaller, like in the list
        view.findViewById<TextView>(R.id.tvEweTitle).text =
            CowLabels.styleMomYear(EweName.title(requireContext(), ewe), color(R.color.ww_parchment_2))
        val parts = ArrayList<String>()
        //the stage is written only when it is not the usual one (a young ewe, a first-lamber)
        if (CowLabels.typeIndex(ewe.cowType).let { it == CowLabels.TYPE_HEIFER || it == CowLabels.TYPE_FIRST_COW }) {
            parts.add(CowLabels.typeLabel(requireContext(), ewe.cowType))
        }
        val born = ewe.created_at
        if (born == null) {
            parts.add(getString(R.string.ewe_birth_unknown))
        } else {
            parts.add(getString(R.string.ewe_born, Calendar.getInstance().apply { timeInMillis = born }.get(Calendar.YEAR)))
            val age = EweCard.ageYears(born, System.currentTimeMillis())
            parts.add(if (age == 0) getString(R.string.ewe_age_under_year) else resources.getQuantityString(R.plurals.ewe_age, age, age))
        }
        //the group is on a line of its own under the birth and the age (the user: not joined to them in one line)
        val group = model.groups.groups.value?.firstOrNull { it.id == ewe.groupId }?.let { getString(R.string.ewe_group, it.name) }
        val government = ewe.electronicTag?.trim()?.takeIf { it.isNotEmpty() }?.let { getString(R.string.ewe_government, it) }
        view.findViewById<TextView>(R.id.tvEweSubtitle).text = listOfNotNull(parts.joinToString(" · "), government, group).joinToString("\n")
    }

    private fun drawState(tags: ChipGroup, ewe: Mom) {
        tags.removeAllViews()
        //the same as in her row of the list (LightRow)
        EweState.of(ewe)?.let { addTag(tags, it.text(requireContext(), ewe), it.color) }
        if (ewe.isNursing && !ewe.isCorpse) {
            val lambs = NursingLambs.of(ewe, model.cowsDetails)
            //without a known lamb there is nothing to open
            val onTap = { NursingLambs.pick(requireActivity(), model, lambs) { if (isAdded) openCard(it) } }
            addTag(tags, NursingLambs.text(requireContext(), lambs), R.color.ewe_add, onTap.takeIf { lambs.isNotEmpty() })
        }
        //what is open is not written here: it is first, in red, in "other events"
        tags.visibility = if (tags.childCount == 0) View.GONE else View.VISIBLE
    }

    //a tag that opens something has the frame of a button; one that only tells is plain text, like in the list
    private fun addTag(tags: ChipGroup, label: String, textColor: Int, onTap: (() -> Unit)? = null) {
        val tag = layoutInflater.inflate(R.layout.item_ewe_tag, tags, false) as TextView
        tag.text = label
        tag.setTextColor(color(textColor))
        if (onTap == null) {
            tag.setPaddingRelative(0, tag.paddingTop, 0, tag.paddingBottom)
        } else {
            tag.setBackgroundResource(R.drawable.shape_ewe_tag_good)
            tag.setOnClickListener { onTap() }
        }
        tags.addView(tag)
    }

    // ----- the lambings -----

    private fun drawSummary(view: View, summary: EweCard.Summary) {
        view.findViewById<TextView>(R.id.tvEweLambings).text = summary.lambings.toString()
        //when no lambing has details nothing is known about the lambs: a line, and not a 0 that looks like a fact
        val known = summary.lambings == 0 || summary.withoutDetails < summary.lambings
        view.findViewById<TextView>(R.id.tvEweLambs).text = if (known) summary.lambs.toString() else getString(R.string.ewe_none)
        view.findViewById<TextView>(R.id.tvEweSurvived).text = if (known) summary.survived.toString() else getString(R.string.ewe_none)
        //the line of an empty table: she had none, or they have no details
        view.findViewById<TextView>(R.id.tvEweNoLambings).setText(if (summary.lambings == 0) R.string.ewe_no_lambings else R.string.ewe_no_lambing_details)
        view.findViewById<TextView>(R.id.tvEweAbortions).text = summary.abortions.toString()
        //lambings that only their number is known: the numbers of the lambs do not include them
        val note = view.findViewById<TextView>(R.id.tvEweWithoutDetails)
        note.visibility = if (summary.withoutDetails > 0) View.VISIBLE else View.GONE
        if (summary.withoutDetails > 0) note.text = resources.getQuantityString(R.plurals.ewe_without_details, summary.withoutDetails, summary.withoutDetails)
    }

    private fun drawLambings(view: View, lambings: List<EweCard.Lambing>) {
        val table = view.findViewById<ViewGroup>(R.id.llEweLambings)
        table.removeAllViews()
        view.findViewById<View>(R.id.tvEweNoLambings).visibility = if (lambings.isEmpty()) View.VISIBLE else View.GONE
        view.findViewById<View>(R.id.llEweTable).visibility = if (lambings.isEmpty()) View.GONE else View.VISIBLE
        lambings.forEachIndexed { index, lambing ->
            val row = layoutInflater.inflate(R.layout.item_ewe_lambing, table, false) as ViewGroup
            val none = getString(R.string.ewe_none)
            val calving = lambing.calving
            val cells = listOf(
                if (calving.calvedAt > 0) month.format(Date(calving.calvedAt)) else none,
                if (lambing.aborted) none else lambing.lambs.toString(),
                sexes(lambing).ifEmpty { none },
                if (lambing.aborted) getString(R.string.ewe_abortion) else LambText.howItWent(requireContext(), calving.difficulty),
                notes(lambing)
            )
            cells.forEachIndexed { column, text ->
                (row.getChildAt(column) as TextView).apply {
                    this.text = text
                    //an abortion is quiet: it is in the table but it is not counted
                    if (lambing.aborted) {
                        setTextColor(color(R.color.ww_ink_soft))
                        setTypeface(typeface, android.graphics.Typeface.ITALIC)
                    }
                }
            }
            //a tap on a row opens the card of that lambing
            row.setOnClickListener { open(LambingCardDialogFragment.of(calving)) }
            if (index > 0) table.addView(layoutInflater.inflate(R.layout.item_ewe_line, table, false))
            table.addView(row)
        }
    }

    //"m, f": a letter for each lamb whose sex is known
    private fun sexes(lambing: EweCard.Lambing): String =
        (List(lambing.males) { getString(R.string.ewe_male) } + List(lambing.females) { getString(R.string.ewe_female) }).joinToString(", ")

    private fun notes(lambing: EweCard.Lambing): String {
        val parts = ArrayList<String>()
        if (lambing.aborted) parts.add(getString(R.string.ewe_not_counted))
        if (lambing.isFirst) parts.add(getString(R.string.ewe_first_lambing))
        if (lambing.calving.outcome == CalvingOutcome.DEAD) parts.add(getString(R.string.ewe_born_dead))
        else if (lambing.died > 0) parts.add(resources.getQuantityString(R.plurals.ewe_lambs_died, lambing.died, lambing.died))
        if (lambing.numbered.isNotEmpty()) {
            //each lamb with its year of birth, like everywhere a number is written
            parts.add(resources.getQuantityString(R.plurals.ewe_lamb_numbers, lambing.numbered.size, lambing.numbered.joinToString(", ") { EweName.of(requireContext(), it) }))
        }
        lambing.calving.notes?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        return parts.joinToString(" · ")
    }

    // ----- the other events -----

    private fun drawOthers(view: View, ewe: Mom) {
        val rows = EweOthers(this, view.findViewById(R.id.llEweOthers)) { open(EweItemDialogFragment.of(it)) }
        rows.draw(ewe, EweCard.others(ewe))
        view.findViewById<View>(R.id.tvEweNoOthers).visibility = if (rows.isEmpty) View.VISIBLE else View.GONE
    }

    private fun color(id: Int): Int = ContextCompat.getColor(requireContext(), id)

    private companion object {
        const val STATE_CALVING_ASKED = "calvingAskedAt"
        const val SMALL_BUTTON_SP = 12.5f
        const val SMALL_BUTTON_DP = 56
    }
}
