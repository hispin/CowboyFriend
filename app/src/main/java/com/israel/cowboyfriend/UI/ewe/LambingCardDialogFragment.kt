package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.CalvingDialogFragment
import com.israel.cowboyfriend.UI.ewe.LambCardDialogFragment.Companion.openCard
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One lambing of a ewe, opened from the table of her card: its day, how it went, its note and the lambs that were born in it. a tap on a lamb opens its card.
 * "edit" and "delete" are at the bottom. it follows the list of the flock, so what is changed in the card of a lamb is shown at once
 */
class LambingCardDialogFragment : EweFormDialogFragment() {

    private val format = SimpleDateFormat("dd/MM/yy", Locale.US)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_lambing_card, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model()._cowsDetails.observe(viewLifecycleOwner) { draw(view) }
    }

    private fun draw(view: View) {
        val flock = model().cowsDetails ?: return
        val ewe = ewe()
        val shown = LambingKey.find(requireArguments(), ewe)
        val lambing = ewe?.let { EweCard.lambings(it, flock) }?.firstOrNull { it.calving === shown }
        //it is not there any more (the ewe or the lambing was deleted)
        if (ewe == null || lambing == null) {
            dismissAllowingStateLoss()
            return
        }
        val calving = lambing.calving
        //a new lambing gets its id when it is sent: from now on it is found by it
        follow(calving)
        val day = if (calving.calvedAt > 0) format.format(Date(calving.calvedAt)) else getString(R.string.ewe_none)
        bindHeader(view, getString(if (lambing.aborted) R.string.lambing_card_abortion else R.string.lambing_card_title, day))
        drawLines(view, lambing)
        drawLambs(view, calving, lambing.lambs, flock)
        bindAddCalf(view, ewe, calving, flock)
        view.findViewById<View>(R.id.btnEweItemEdit).setOnClickListener { openEweForm(ewe, LambingEditDialogFragment.of(calving)) }
        view.findViewById<View>(R.id.btnEweItemDelete).apply {
            visibility = if (model().records.canDelete()) View.VISIBLE else View.GONE
            setOnClickListener { LambingDelete(requireActivity(), model()).ask(ewe, calving) }
        }
    }

    //cattle: a calving takes one calf. one that has none (it was removed) gets it here, with the screen of the calf, with its photo and its voice. it is
    //born on the day of this calving, so it joins it; after the save this card is seen again
    private fun bindAddCalf(view: View, mother: Mom, calving: Calving, flock: List<Cow>) {
        val button = view.findViewById<View>(R.id.btnLambingAddCalf)
        val motherId = mother.id
        val shown = resources.getBoolean(R.bool.card_calving_single) && calving.outcome == CalvingOutcome.ALIVE && calving.calvedAt > 0 &&
            !CalfLambingDialogFragment.hasCalf(calving, flock)
        button.visibility = if (shown && motherId != null) View.VISIBLE else View.GONE
        button.setOnClickListener {
            val manager = requireActivity().supportFragmentManager
            //a second tap while the screen opens does not open another one
            if (manager.isStateSaved || manager.findFragmentByTag(CALF_TAG) != null) return@setOnClickListener
            CalvingDialogFragment.newInstance(motherId, calving).show(manager, CALF_TAG)
        }
    }

    /** this is the lambing that the card shows (the edit may change its day) */
    fun follow(calving: Calving) = LambingKey.put(requireArguments(), calving)

    // ----- the details -----

    private fun drawLines(view: View, lambing: EweCard.Lambing) {
        val list = view.findViewById<ViewGroup>(R.id.llLambingLines)
        list.removeAllViews()
        val calving = lambing.calving
        line(list, R.string.ewe_col_date, if (calving.calvedAt > 0) format.format(Date(calving.calvedAt)) else null)
        if (!lambing.aborted) {
            line(list, R.string.lambing_card_born, lambing.lambs.toString())
            line(list, R.string.ewe_col_went, LambText.howItWent(requireContext(), calving.difficulty))
            line(list, R.string.lambing_milk_short, calving.milkScore?.let { getString(R.string.lambing_milk_of, it, Calving.MAX_MILK) })
        }
        //what the table writes in its column of the notes, without the numbers of the lambs: they are in the list below
        line(list, R.string.ewe_col_notes, listOfNotNull(
            getString(R.string.ewe_not_counted).takeIf { lambing.aborted },
            getString(R.string.ewe_first_lambing).takeIf { lambing.isFirst },
            when {
                calving.outcome == CalvingOutcome.DEAD -> getString(R.string.ewe_born_dead)
                lambing.died > 0 -> resources.getQuantityString(R.plurals.ewe_lambs_died, lambing.died, lambing.died)
                else -> null
            }
        ).joinToString(" · "))
        line(list, R.string.lambing_note, calving.notes)
        line(list, R.string.lambing_place, if (calving.latitude != null && calving.longitude != null) getString(R.string.lambing_place_saved) else null)
        line(list, R.string.ewe_item_by, calving.recordedBy)
    }

    //a line of the page: the name of the field and its text; nothing for an empty one
    private fun line(list: ViewGroup, label: Int, text: String?) {
        if (text.isNullOrBlank()) return
        if (list.childCount > 0) list.addView(layoutInflater.inflate(R.layout.item_ewe_line, list, false))
        val row = layoutInflater.inflate(R.layout.item_ewe_detail, list, false)
        row.findViewById<TextView>(R.id.tvEweDetailLabel).setText(label)
        row.findViewById<TextView>(R.id.tvEweDetailText).text = text.trim()
        list.addView(row)
    }

    // ----- the lambs -----

    //a row for every lamb that is in the list, and a line for the ones that were born and are not in it
    private fun drawLambs(view: View, calving: Calving, born: Int, flock: List<Cow>) {
        val list = view.findViewById<ViewGroup>(R.id.llLambingLambs)
        list.removeAllViews()
        val byId = flock.associateBy { it.id }
        val lambs = calving.calfIds.mapNotNull { byId[it] }
        val aborted = calving.outcome == CalvingOutcome.ABORTED
        view.findViewById<View>(R.id.tvLambingLambsTitle).visibility = if (aborted) View.GONE else View.VISIBLE
        lambs.forEach { lamb ->
            val row = layoutInflater.inflate(R.layout.item_ewe_other, list, false)
            row.findViewById<TextView>(R.id.tvEweOtherDay).text = EweName.inList(requireContext(), lamb)
            row.findViewById<TextView>(R.id.tvEweOtherText).text = lambText(lamb)
            row.setOnClickListener { openCard(lamb) }
            list.addView(row)
        }
        val missing = born - lambs.size
        view.findViewById<TextView>(R.id.tvLambingNotListed).apply {
            visibility = if (!aborted && missing > 0) View.VISIBLE else View.GONE
            //born dead: it is not "missing from the list", there was never an animal for it
            val why = if (calving.outcome == CalvingOutcome.DEAD) R.plurals.lambing_card_born_dead else R.plurals.lambing_card_not_listed
            if (missing > 0) text = resources.getQuantityString(why, missing, missing)
        }
    }

    //"female · age: 3 months · birth 4.2 kg · dead"
    private fun lambText(lamb: Cow): String = listOfNotNull(
        LambText.sexAndAge(requireContext(), lamb),
        lamb.weighings.firstOrNull { it.kind == WeighingKind.BIRTH }?.let { getString(R.string.lamb_birth) + " " + getString(R.string.lambing_kg, Weighings.kgText(it.weightKg)) },
        getString(R.string.lamb_dead).takeIf { lamb.isCorpse }
    ).joinToString(" · ")

    companion object {
        private const val CALF_TAG = "CalvingDialogFragment"

        /** the card of this lambing */
        fun of(calving: Calving) = LambingCardDialogFragment().apply { arguments = Bundle().also { LambingKey.put(it, calving) } }
    }
}
