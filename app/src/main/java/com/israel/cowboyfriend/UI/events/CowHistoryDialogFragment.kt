package com.israel.cowboyfriend.UI.events

import android.annotation.SuppressLint
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowHistory
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.EventSummary
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The history of one animal: its open events at the top (each with "add a treatment" and "close"), then one timeline, the latest first, of its closed
 * events (with the treatments that point to them), its treatments and, for a mother, its calvings. the filters show only the events, only the
 * treatments or only the calvings. the list is worked out by [CowHistory]; this screen follows the list of the cows, so a change that is made from
 * here (a treatment, a closed event) or that comes from the server shows at once. it gets the id of the animal as its only argument, so it survives a
 * rotation.
 */
class CowHistoryDialogFragment : DialogFragment() {

    private var viewModel: MyViewModelSupbase? = null
    private var dialogs: CowEventDialogs? = null
    private var cowId: Int = -1
    private var filter = CowHistory.Filter.ALL
    private var list: RecyclerView? = null
    private var tvEmpty: TextView? = null
    private var tvTitle: TextView? = null
    private val filterChips = LinkedHashMap<CowHistory.Filter, TextView>()
    private val adapter = HistoryAdapter()

    private val dayFormat = SimpleDateFormat("dd/MM/yy", Locale.US)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_cow_history, container, false)
        val model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        viewModel = model
        dialogs = CowEventDialogs(requireActivity(), model)
        cowId = requireArguments().getInt(ARG_COW_ID, -1)
        tvTitle = view.findViewById(R.id.tvCowHistoryTitle)
        tvEmpty = view.findViewById(R.id.tvCowHistoryEmpty)

        //one column in portrait, two in landscape (the same setting as the cow cards); a title takes the whole row
        val columns = resources.getInteger(R.integer.cow_list_columns)
        list = view.findViewById<RecyclerView>(R.id.rcCowHistory).also { recycler ->
            recycler.layoutManager = GridLayoutManager(requireContext(), columns).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int): Int = if (adapter.isHeader(position)) columns else 1
                }
            }
            recycler.adapter = adapter
        }

        view.findViewById<View>(R.id.ibCowHistoryClose).setOnClickListener { dismiss() }
        view.findViewById<View>(R.id.btnCowHistoryAdd).setOnClickListener { cow()?.let { dialogs?.showActions(it, withHistory = false) } }
        buildFilters(view.findViewById(R.id.llCowHistoryFilters))

        //the list of the cows changes when something is saved here or comes from the server: the history is worked out again
        model._cowsDetails.observe(viewLifecycleOwner) { refresh() }
        refresh()
        return view
    }

    private fun cow(): Cow? = viewModel?.cowsDetails?.firstOrNull { it.id == cowId }

    //the filters: all, events, treatments, calvings (the chosen one is dark, the same chips as the filters of the list of the cows)
    private fun buildFilters(row: ViewGroup) {
        val names = listOf(
            CowHistory.Filter.ALL to R.string.history_filter_all,
            CowHistory.Filter.EVENTS to R.string.history_filter_events,
            CowHistory.Filter.TREATMENTS to R.string.history_filter_treatments,
            CowHistory.Filter.CALVINGS to R.string.history_filter_calvings
        )
        //four equal segments of one bar (a weight of 1 each), so all of them are on the screen at once and nothing scrolls
        for ((kind, nameRes) in names) {
            val chip = TextView(requireContext(), null, 0, R.style.Ww_Segment).apply {
                setText(nameRes)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener {
                    filter = kind
                    refresh()
                }
            }
            filterChips[kind] = chip
            row.addView(chip)
        }
    }

    //the title, the filters and the rows are drawn again from the animal as it is now
    private fun refresh() {
        val cow = cow()
        if (cow == null) {
            //the animal is not in the list any more (deleted on the server): there is nothing to show
            if (isAdded) dismissAllowingStateLoss()
            return
        }
        tvTitle?.text = getString(R.string.history_title_cow, getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow)))
        filterChips.forEach { (kind, chip) -> chip.isSelected = kind == filter }
        val rows = CowHistory.build(cow, filter)
        adapter.submit(cow, rows)
        tvEmpty?.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onStart() {
        super.onStart()
        //the dialog covers the whole screen; the window is brown, so the status bar blends with the header
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark)))
        }
    }

    //the list: a title of a group, or the card of an event, a treatment or a calving
    private inner class HistoryAdapter : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

        private var cow: Cow? = null
        private var rows: List<CowHistory.Row> = emptyList()

        @SuppressLint("NotifyDataSetChanged")
        fun submit(cow: Cow, rows: List<CowHistory.Row>) {
            this.cow = cow
            this.rows = rows
            //the history of one animal is short, and a change can touch any row (a treatment moves inside its event), so all are drawn again
            notifyDataSetChanged()
        }

        fun isHeader(position: Int): Boolean = rows.getOrNull(position) is CowHistory.Row.Header

        override fun getItemCount(): Int = rows.size

        override fun getItemViewType(position: Int): Int = if (isHeader(position)) TYPE_HEADER else TYPE_CARD

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val inflater = LayoutInflater.from(parent.context)
            return if (viewType == TYPE_HEADER) {
                object : RecyclerView.ViewHolder(inflater.inflate(R.layout.item_history_header, parent, false)) {}
            } else {
                CardHolder(inflater.inflate(R.layout.item_history_card, parent, false))
            }
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val cow = cow ?: return
            when (val row = rows[position]) {
                is CowHistory.Row.Header ->
                    (holder.itemView as TextView).setText(if (row.open) R.string.history_open_title else R.string.history_rest_title)
                is CowHistory.Row.EventRow -> (holder as CardHolder).bindEvent(cow, row)
                is CowHistory.Row.TreatmentRow -> (holder as CardHolder).bindTreatment(row.treatment)
                is CowHistory.Row.CalvingRow -> (holder as CardHolder).bindCalving(row.calving)
                is CowHistory.Row.WeanedRow -> (holder as CardHolder).bindWeaning(row.weanedAt)
            }
        }
    }

    //the card of a row: the parts that a kind of row does not have are hidden
    private inner class CardHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val strip: View = view.findViewById(R.id.vHistoryStrip)
        private val title: TextView = view.findViewById(R.id.tvHistoryTitle)
        private val status: TextView = view.findViewById(R.id.tvHistoryStatus)
        private val date: TextView = view.findViewById(R.id.tvHistoryDate)
        private val detail: TextView = view.findViewById(R.id.tvHistoryDetail)
        private val treatments: ViewGroup = view.findViewById(R.id.llHistoryTreatments)
        private val actions: View = view.findViewById(R.id.llHistoryActions)
        private val addTreatment: View = view.findViewById(R.id.btnHistoryAddTreatment)
        private val closeEvent: View = view.findViewById(R.id.btnHistoryCloseEvent)

        fun bindEvent(cow: Cow, row: CowHistory.Row.EventRow) {
            val event = row.event
            val context = itemView.context
            val tone = EventSummary.toneOf(event, cow.treatments)
            strip.setBackgroundColor(
                ContextCompat.getColor(
                    context, when (tone) {
                        EventSummary.Tone.PROBLEM -> R.color.ww_rust
                        EventSummary.Tone.TREATED, EventSummary.Tone.NEAR -> R.color.ww_brass
                        EventSummary.Tone.STATE -> R.color.ww_turquoise
                        EventSummary.Tone.CLOSED -> R.color.ww_saddle
                    }
                )
            )
            title.text = EventLabels.title(context, event)
            date.text = dayFormat.format(Date(event.openedAt))
            showStatus(
                when (tone) {
                    //a suspected abortion waits for a check; it is not "not treated"
                    EventSummary.Tone.PROBLEM ->
                        if (event is SuspectedAbortion) context.getString(R.string.event_status_awaiting) else context.getString(R.string.event_status_untreated)
                    EventSummary.Tone.TREATED -> context.getString(R.string.event_status_treated)
                    EventSummary.Tone.NEAR -> context.getString(R.string.event_status_near)
                    EventSummary.Tone.STATE -> context.getString(R.string.event_status_open)
                    //a pregnancy check was not "closed": it was done
                    EventSummary.Tone.CLOSED -> if (event is com.israel.cowboyfriend.classes.PregnancyCheck) context.getString(R.string.check_status_done)
                        else context.getString(R.string.event_status_closed, dayFormat.format(Date(event.closedAt ?: event.openedAt)))
                },
                when (tone) {
                    EventSummary.Tone.PROBLEM -> R.drawable.shape_ww_chip_bad_bg
                    EventSummary.Tone.TREATED, EventSummary.Tone.NEAR -> R.drawable.shape_ww_chip_warn_bg
                    else -> R.drawable.shape_ww_chip_info_bg
                },
                if (tone == EventSummary.Tone.PROBLEM) R.color.ww_rust_dark else R.color.ww_ink
            )
            showDetail(EventLabels.detail(context, event))

            //the treatments of the event, one line each
            treatments.removeAllViews()
            for (treatment in row.treatments) treatments.addView(treatmentLine(treatment))
            treatments.visibility = if (row.treatments.isEmpty()) View.GONE else View.VISIBLE

            //an event that is open can get a treatment (a problem) and can be closed; a dead animal changes nothing
            val canChange = event.isOpen() && !cow.isCorpse
            actions.visibility = if (canChange) View.VISIBLE else View.GONE
            addTreatment.visibility = if (event.isProblem()) View.VISIBLE else View.GONE
            addTreatment.setOnClickListener { dialogs?.showAddTreatment(cow, event) }
            closeEvent.setOnClickListener { dialogs?.confirmCloseEvent(cow, event) }
        }

        fun bindTreatment(treatment: Treatment) {
            val context = itemView.context
            strip.setBackgroundColor(ContextCompat.getColor(context, R.color.ww_turquoise))
            title.text = treatmentTitle(treatment)
            date.text = dayFormat.format(Date(treatment.date))
            status.visibility = View.GONE
            val parts = ArrayList<String>()
            treatment.dose?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            //where the animal was when it was treated
            treatment.location?.takeIf { it.isNotBlank() }?.let { parts.add(context.getString(R.string.history_location, it)) }
            treatment.nextDoseDate?.let { parts.add(context.getString(R.string.history_next_dose, dayFormat.format(Date(it)))) }
            treatment.notes?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            showDetail(parts.takeIf { it.isNotEmpty() }?.joinToString(" · "))
            treatments.visibility = View.GONE
            actions.visibility = View.GONE
        }

        fun bindCalving(calving: Calving) {
            val context = itemView.context
            //a calving with a live calf is brass, a calving without a calf (a dead calf, an abortion) is the quiet brown
            strip.setBackgroundColor(ContextCompat.getColor(context, if (calving.outcome == CalvingOutcome.ALIVE) R.color.ww_brass else R.color.ww_saddle))
            title.text = when {
                calving.outcome == CalvingOutcome.ABORTED -> context.getString(R.string.history_calving_aborted)
                calving.outcome == CalvingOutcome.DEAD -> context.getString(R.string.history_calving_dead)
                calving.litterSize > 1 -> context.getString(R.string.history_calving_litter, calving.litterSize)
                else -> context.getString(R.string.history_calving)
            }
            date.text = dayFormat.format(Date(calving.calvedAt))
            status.visibility = View.GONE
            //how it went (when it was not a plain one), the numbers of the calves that are in the herd, and the notes
            val parts = ArrayList<String>()
            CalvingDifficulty.LABELS.getOrNull(calving.difficulty)?.takeIf { calving.difficulty != CalvingDifficulty.NONE }
                ?.let { parts.add(context.getString(it)) }
            val herd = viewModel?.cowsDetails.orEmpty()
            val calves = calving.calfIds.mapNotNull { id -> herd.firstOrNull { it.id == id }?.number }
            if (calves.isNotEmpty()) parts.add(context.getString(R.string.history_calving_calves, calves.joinToString(", ")))
            calving.notes?.takeIf { it.isNotBlank() }?.let { parts.add(it) }
            showDetail(parts.takeIf { it.isNotEmpty() }?.joinToString(" · "))
            treatments.visibility = View.GONE
            actions.visibility = View.GONE
        }

        //the weaning: only its name and the day
        fun bindWeaning(weanedAt: Long) {
            strip.setBackgroundColor(ContextCompat.getColor(itemView.context, R.color.ww_brass))
            title.setText(R.string.history_weaning)
            date.text = dayFormat.format(Date(weanedAt))
            status.visibility = View.GONE
            showDetail(null)
            treatments.visibility = View.GONE
            actions.visibility = View.GONE
        }

        private fun showStatus(text: String, backgroundRes: Int, colorRes: Int) {
            status.text = text
            status.setBackgroundResource(backgroundRes)
            status.setTextColor(ContextCompat.getColor(itemView.context, colorRes))
            status.visibility = View.VISIBLE
        }

        private fun showDetail(text: String?) {
            detail.text = text
            detail.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }

        //"vaccine · Bovilis": the kind and the product
        private fun treatmentTitle(treatment: Treatment): String = EventLabels.treatmentTitle(itemView.context, treatment)

        //a treatment of an event as one small line under it
        private fun treatmentLine(treatment: Treatment): TextView = TextView(itemView.context).apply {
            val what = listOfNotNull(treatmentTitle(treatment), treatment.dose?.takeIf { it.isNotBlank() }).joinToString(" · ")
            text = context.getString(R.string.history_treatment_line, what, dayFormat.format(Date(treatment.date)))
            setTextColor(ContextCompat.getColor(context, R.color.ww_ink))
            textSize = 15f
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.heebo_medium)
            setPadding(0, 2, 0, 2)
        }
    }

    companion object {
        private const val ARG_COW_ID = "cowId"
        private const val TYPE_HEADER = 0
        private const val TYPE_CARD = 1

        //the history of the animal with this id (it is found in the list of the cows when the screen draws)
        fun newInstance(cowId: Int) = CowHistoryDialogFragment().apply { arguments = Bundle().apply { putInt(ARG_COW_ID, cowId) } }
    }
}
