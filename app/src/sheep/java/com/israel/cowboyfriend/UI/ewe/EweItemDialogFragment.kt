package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.WeighingRows
import com.israel.cowboyfriend.UI.ewe.LambCardDialogFragment.Companion.openWeighings
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One event, treatment or weighing, opened from "other events" of the card. all of them can be fixed ("edit" opens the same form that made them) and deleted
 * here, and an event that is open can also get a treatment and be closed. it follows the list of the flock, so a treatment that is added from here is shown at once
 */
class EweItemDialogFragment : EweFormDialogFragment() {

    private val format = SimpleDateFormat("dd/MM/yy", Locale.US)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_ewe_item, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        model()._cowsDetails.observe(viewLifecycleOwner) { draw(view) }
    }

    private fun draw(view: View) {
        val ewe = animal()
        val id = itemId
        val event = ewe?.events?.firstOrNull { it.id == id }
        val treatment = ewe?.treatments?.firstOrNull { it.id == id }
        val weighing = ewe?.weighings?.firstOrNull { it.id == id }
        view.findViewById<ViewGroup>(R.id.llEweItemLines).removeAllViews()
        view.findViewById<View>(R.id.btnEweItemAll).visibility = if (weighing != null) View.VISIBLE else View.GONE
        when {
            ewe != null && event != null -> drawEvent(view, ewe, event)
            ewe != null && treatment != null -> drawTreatment(view, ewe, treatment)
            ewe != null && weighing != null -> drawWeighing(view, ewe, weighing)
            //it is not there any more (it was deleted here, or the ewe left)
            model().cowsDetails != null -> dismissAllowingStateLoss()
        }
    }

    // ----- what is shown -----

    //a line of the page: the name of the field and its text; nothing for an empty one
    private fun line(view: View, label: Int, text: String?) {
        if (text.isNullOrBlank()) return
        val list = view.findViewById<ViewGroup>(R.id.llEweItemLines)
        if (list.childCount > 0) list.addView(layoutInflater.inflate(R.layout.item_ewe_line, list, false))
        val row = layoutInflater.inflate(R.layout.item_ewe_detail, list, false)
        row.findViewById<TextView>(R.id.tvEweDetailLabel).setText(label)
        row.findViewById<TextView>(R.id.tvEweDetailText).text = text.trim()
        list.addView(row)
    }

    private fun drawEvent(view: View, ewe: Cow, event: Event) {
        bindHeader(view, EventLabels.title(requireContext(), event))
        val open = EweCard.staysOpen(event) && !ewe.isCorpse
        view.findViewById<TextView>(R.id.tvEweItemState).apply {
            visibility = if (open) View.VISIBLE else View.GONE
            if (open) {
                val treated = event.isTreated(ewe.treatments)
                text = EweOpenText.of(requireContext(), event, ewe.treatments)
                setBackgroundResource(if (treated) R.drawable.shape_ewe_row_treated else R.drawable.shape_ewe_row_bad)
                setTextColor(ContextCompat.getColor(requireContext(), if (treated) R.color.ewe_treated else R.color.ww_rust_dark))
            }
        }
        line(view, R.string.ewe_col_date, if (event.openedAt > 0) format.format(Date(event.openedAt)) else null)
        //a check and a death are of one day: they were never "closed"
        if (!event.isOpen() && event !is PregnancyCheck && event !is Death) line(view, R.string.ewe_item_closed, event.closedAt?.let { format.format(Date(it)) })
        line(view, R.string.ewe_item_details, EventLabels.detail(requireContext(), event))
        line(view, R.string.ewe_item_treatments, ewe.treatments.filter { it.treats(event.id.orEmpty()) }.sortedBy { it.date }.joinToString("\n") { treatment ->
            listOfNotNull(format.format(Date(treatment.date)), EventLabels.treatmentTitle(requireContext(), treatment), treatment.dose?.takeIf { it.isNotBlank() }).joinToString(" · ")
        })
        line(view, R.string.ewe_item_by, event.recordedBy)
        drawActions(view, ewe, event, open)
        val form = if (event is PregnancyCheck) EweCheckDialogFragment() else EweEventDialogFragment()
        bindChange(view, ewe, form, model().records.canDelete()) { EweItemDelete(requireActivity(), model()).event(ewe, event) }
    }

    //"edit" opens [form] with what is saved, and "delete" asks first; an item that the user may not delete has no such button
    private fun bindChange(view: View, ewe: Cow, form: EweFormDialogFragment, canDelete: Boolean, onDelete: () -> Unit) {
        view.findViewById<View>(R.id.btnEweItemEdit).setOnClickListener { openEweForm(ewe, form.forItem(itemId)) }
        view.findViewById<View>(R.id.btnEweItemDelete).apply {
            visibility = if (canDelete) View.VISIBLE else View.GONE
            setOnClickListener { onDelete() }
        }
    }

    //only what is open can be changed
    private fun drawActions(view: View, ewe: Cow, event: Event, open: Boolean) {
        view.findViewById<View>(R.id.btnEweItemTreat).apply {
            visibility = if (open && event.isProblem()) View.VISIBLE else View.GONE
            setOnClickListener { openEweForm(ewe, EweTreatmentDialogFragment.forProblem(event.id)) }
        }
        view.findViewById<TextView>(R.id.btnEweItemClose).apply {
            visibility = if (open) View.VISIBLE else View.GONE
            setText(if (event is SuspectedAbortion) R.string.abortion_resolve_title else R.string.history_close_event)
            setOnClickListener { if (event is SuspectedAbortion) askAbortion(ewe, event) else askClose(ewe, event) }
        }
    }

    //what only an open event has
    private fun hideEventActions(view: View) =
        listOf(R.id.tvEweItemState, R.id.btnEweItemTreat, R.id.btnEweItemClose).forEach { view.findViewById<View>(it).visibility = View.GONE }

    private fun drawWeighing(view: View, animal: Cow, weighing: Weighing) {
        bindHeader(view, getString(R.string.ewe_weighing, Weighings.kgText(weighing.weightKg)))
        hideEventActions(view)
        line(view, R.string.ewe_col_date, if (weighing.weighedAt > 0) format.format(Date(weighing.weighedAt)) else null)
        line(view, R.string.ewe_item_weighing_kind, getString(WeighingRows.labelOf(weighing.kind)))
        line(view, R.string.ewe_item_by, weighing.recordedBy)
        view.findViewById<View>(R.id.btnEweItemAll).setOnClickListener { openWeighings(animal) }
        //the server lets the one who wrote a weighing delete it too
        val mine = weighing.recordedBy?.equals(model().currentEmail(), ignoreCase = true) == true
        bindChange(view, animal, LambWeighingDialogFragment(), mine || model().records.canDelete()) { EweItemDelete(requireActivity(), model()).weighing(animal, weighing) }
    }

    private fun drawTreatment(view: View, ewe: Cow, treatment: Treatment) {
        bindHeader(view, EventLabels.treatmentTitle(requireContext(), treatment))
        hideEventActions(view)
        line(view, R.string.ewe_col_date, format.format(Date(treatment.date)))
        line(view, R.string.ewe_treatment_dose, treatment.dose)
        line(view, R.string.treatment_for_event, ewe.events.filter { treatment.treats(it.id.orEmpty()) }.joinToString(", ") { EventLabels.title(requireContext(), it) })
        line(view, R.string.ewe_item_place, treatment.location)
        line(view, R.string.treatment_next_dose, treatment.nextDoseDate?.let { format.format(Date(it)) })
        line(view, R.string.lambing_note, listOfNotNull(treatment.reason, treatment.notes).filter { it.isNotBlank() }.joinToString(" · "))
        line(view, R.string.ewe_item_given, treatment.animalIds.size.takeIf { it > 1 }?.let { getString(R.string.ewe_item_given_many, it) })
        line(view, R.string.ewe_item_by, treatment.recordedBy)
        bindChange(view, ewe, EweTreatmentDialogFragment(), model().records.canDelete()) { EweItemDelete(requireActivity(), model()).treatment(ewe, treatment) }
    }

    // ----- the end of an event -----

    private fun nameOf(ewe: Cow) = EweName.title(requireContext(), ewe)

    private fun askClose(ewe: Cow, event: Event) = EwePicker.ask(
        requireActivity(), model(), getString(R.string.history_close_event),
        getString(R.string.history_close_event_message, EventLabels.title(requireContext(), event), nameOf(ewe)), getString(R.string.history_close_event), serious = false
    ) { model().dbCloseEvent(ewe, event, closed()) }

    //a suspicion is not "over": it is decided
    private fun askAbortion(ewe: Cow, event: SuspectedAbortion) = EwePicker.show(
        requireActivity(), model(), getString(R.string.abortion_resolve_title),
        listOf(
            EwePicker.Row(getString(R.string.abortion_ruled_out)) { model().dbResolveSuspectedAbortion(ewe, event, false, closed()) },
            EwePicker.Row(getString(R.string.abortion_confirmed), serious = true) { model().dbResolveSuspectedAbortion(ewe, event, true, closed()) }
        ),
        getString(R.string.abortion_resolve_message, nameOf(ewe))
    )

    private fun closed() = object : CowRepositoryCB {
        override fun onRequestResult(result: Int) {
            if (!isAdded) return
            Toast.makeText(requireContext(), if (result == 1) R.string.event_closed else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
            if (result == 1) {
                model().tours.dbLoadTourState()
                dismiss()
            }
        }
    }

    companion object {
        /** the screen of the event, the treatment or the weighing with this id */
        fun of(itemId: String) = EweItemDialogFragment().forItem(itemId)
    }
}
