package com.israel.cowboyfriend.UI.ewe

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.fragment.app.DialogFragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.HealthIssues
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.EventLabels
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The rows of the events in the card of a ewe and of a lamb: the day and what happened. what is open is first, with a sign, bold and red in a thin red frame,
 * in the same size as the other rows. [onOpen] gets the id of the event, the treatment or the weighing that was tapped
 */
class EweOthers(private val card: DialogFragment, private val list: ViewGroup, private val onOpen: (String) -> Unit) {

    private val context = card.requireContext()
    private val shortDay = SimpleDateFormat("dd/MM", Locale.US)
    private val fullDay = SimpleDateFormat("dd/MM/yy", Locale.US)

    val isEmpty: Boolean get() = list.childCount == 0

    /** draws all the rows again */
    fun draw(animal: Cow, others: List<EweCard.Other>) {
        list.removeAllViews()
        //an animal that was saved before there were events has only the list of its problems: they are open, without a day
        if (animal.events.isEmpty() && !animal.isCorpse) {
            HealthIssues.labels(context, animal.healthIssues.filter { it != HealthEvents.PREGNANT })
                .forEach { add(0L, joined(it, context.getString(R.string.event_status_open)), open = true) }
        }
        for (other in others) {
            val text = when (other) {
                is EweCard.Other.OfEvent -> eventText(other.event, animal.treatments)
                is EweCard.Other.OfTreatment -> treatmentText(other.treatment)
                is EweCard.Other.OfWeighing -> context.getString(R.string.ewe_weighing, Weighings.kgText(other.weighing.weightKg))
                is EweCard.Other.Weaned -> context.getString(R.string.history_weaning)
            }
            //an event, a treatment and a weighing open with a tap
            val id = when (other) {
                is EweCard.Other.OfEvent -> other.event.id
                is EweCard.Other.OfTreatment -> other.treatment.id
                is EweCard.Other.OfWeighing -> other.weighing.id
                is EweCard.Other.Weaned -> null
            }
            add(other.day, text, EweCard.isOpen(other, animal), id?.let { { onOpen(it) } })
        }
    }

    /** one row; [day] is 0 when it is not known */
    fun add(day: Long, text: String, open: Boolean = false, onTap: (() -> Unit)? = null) {
        val row = card.layoutInflater.inflate(R.layout.item_ewe_other, list, false)
        val dayView = row.findViewById<TextView>(R.id.tvEweOtherDay)
        val textView = row.findViewById<TextView>(R.id.tvEweOtherText)
        dayView.text = if (day > 0) fullDay.format(Date(day)) else context.getString(R.string.ewe_none)
        textView.text = if (open) context.getString(R.string.ewe_open_sign, text) else text
        row.findViewById<View>(R.id.tvEweOtherArrow).visibility = if (onTap == null) View.GONE else View.VISIBLE
        if (onTap != null) row.setOnClickListener { onTap() }
        if (open) {
            row.setBackgroundResource(R.drawable.shape_ewe_row_open)
            listOf(dayView, textView).forEach { it.setTextColor(ContextCompat.getColor(context, R.color.ww_rust_dark)) }
            textView.typeface = ResourcesCompat.getFont(context, R.font.heebo_bold)
        }
        list.addView(row)
    }

    private fun joined(vararg parts: String?): String = parts.filterNotNull().joinToString(" · ")

    //"lameness · right leg · closed": what it is, its details, and when it was over
    private fun eventText(event: Event, treatments: List<Treatment>): String {
        val state = when {
            //a check is a fact of one day: it is never open or closed
            event is PregnancyCheck -> null
            event is SuspectedAbortion && event.isOpen() -> context.getString(R.string.event_status_awaiting)
            EweCard.staysOpen(event) -> context.getString(if (event.isTreated(treatments)) R.string.ewe_open_treated else R.string.event_status_open)
            event.isProblem() -> event.closedAt?.let { context.getString(R.string.event_status_closed, shortDay.format(Date(it))) }
            else -> null
        }
        return joined(EventLabels.title(context, event), EventLabels.detail(context, event), state)
    }

    private fun treatmentText(treatment: Treatment): String = joined(
        context.getString(R.string.ewe_treatment, EventLabels.treatmentTitle(context, treatment)),
        treatment.dose?.trim()?.takeIf { it.isNotEmpty() },
        treatment.reason?.trim()?.takeIf { it.isNotEmpty() },
        treatment.notes?.trim()?.takeIf { it.isNotEmpty() },
        treatment.nextDoseDate?.let { context.getString(R.string.history_next_dose, fullDay.format(Date(it))) }
    )
}
