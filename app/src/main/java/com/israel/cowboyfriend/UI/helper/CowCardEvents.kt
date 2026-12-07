package com.israel.cowboyfriend.UI.helper

import android.content.Context
import android.content.ContextWrapper
import android.content.res.ColorStateList
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.TextViewCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.WeighingDialogFragment
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.EventSummary
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.global.EventLabels
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The chips of the cow card that show the events and the treatments of the animal: up to two events (the open ones first, then the ones that
 * were closed lately) with "+N" for the rest, the last treatment (or a warning while the milk or the meat cannot be used), and the button
 * "+ event". what is shown is decided by [EventSummary]; this object only gives it a text and a color. a tap on a chip opens the history of the
 * animal, a tap on "+ event" opens the menu of what can be added
 */
object CowCardEvents {

    //the views of the card that this object fills
    class Chips(val event1: TextView, val event2: TextView, val more: TextView, val treatment: TextView, val add: TextView, val weight: TextView)

    @JvmStatic
    fun bind(context: Context, cow: Cow, chips: Chips, now: Long, openHistory: Runnable, openActions: Runnable) {
        //a dead animal shows no events (its history is still reachable from the button)
        val items = if (cow.isCorpse) emptyList() else EventSummary.shownEvents(cow, now, com.israel.cowboyfriend.global.AppSettings.closedEventsMillis(context))
        val shown = items.take(EventSummary.MAX_EVENT_CHIPS)
        listOf(chips.event1, chips.event2).forEachIndexed { index, chip ->
            val item = shown.getOrNull(index)
            if (item == null) hide(chip) else showEvent(context, chip, item, now, openHistory)
        }

        val hidden = items.size - shown.size
        if (hidden > 0) {
            style(context, chips.more, R.drawable.shape_ww_chip_info_bg, 0, R.color.ww_ink)
            chips.more.text = context.getString(R.string.event_chip_more, hidden)
            chips.more.setOnClickListener { openHistory.run() }
            chips.more.visibility = View.VISIBLE
        } else {
            hide(chips.more)
        }

        showTreatment(context, cow, chips.treatment, now, openHistory)
        showWeight(context, cow, chips.weight)

        //the button that adds an event or a treatment, or opens the history
        chips.add.setOnClickListener { openActions.run() }
        chips.add.visibility = View.VISIBLE
    }

    //the weighing button of the card: the last weight and its day, or "weighing" while there is none; a tap opens the window of the weighings, and the
    //chip is drawn again after a change there. a dead animal shows it only when it was weighed
    private fun showWeight(context: Context, cow: Cow, chip: TextView) {
        val last = Weighings.latest(cow.weighings)
        if (last == null && cow.isCorpse) {
            hide(chip)
            return
        }
        style(context, chip, R.drawable.shape_ww_chip_info_bg, R.drawable.ic_chip_weight, R.color.ww_ink)
        chip.text = if (last == null) context.getString(R.string.weighing_chip_empty)
        else context.getString(R.string.weighing_chip_last, Weighings.kgText(last.weightKg), dayText(last.weighedAt))
        chip.setOnClickListener {
            val activity = activityOf(context) ?: return@setOnClickListener
            val id = cow.id ?: return@setOnClickListener
            val manager = activity.supportFragmentManager
            //a second tap while the window opens does not open another one
            if (manager.isStateSaved || manager.findFragmentByTag(WeighingDialogFragment.TAG) != null) return@setOnClickListener
            val model = ViewModelProvider(activity)[MyViewModelSupbase::class.java]
            manager.setFragmentResultListener(WeighingDialogFragment.resultKey(id), activity) { _, _ ->
                showWeight(context, model.weighings.cowOf(id) ?: cow, chip)
            }
            WeighingDialogFragment.newInstance(id).show(manager, WeighingDialogFragment.TAG)
        }
        chip.visibility = View.VISIBLE
    }

    //the screen that a context belongs to (the context of a view may wrap it)
    private fun activityOf(context: Context): FragmentActivity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return current
            current = current.baseContext
        }
        return null
    }

    private fun showEvent(context: Context, chip: TextView, item: EventSummary.Item, now: Long, openHistory: Runnable) {
        styleEvent(context, chip, item, now)
        chip.setOnClickListener { openHistory.run() }
        chip.visibility = View.VISIBLE
    }

    /**
     * gives [chip] the color, the icon and the text of [item] (an event with its tone): the chips of the card and the lines of the short list of the
     * edit window are the same. a death is only its name and its day (it has no "closed")
     */
    fun styleEvent(context: Context, chip: TextView, item: EventSummary.Item, now: Long) {
        val title = EventLabels.title(context, item.event)
        val (background, icon, color) = when (item.tone) {
            EventSummary.Tone.PROBLEM -> Triple(R.drawable.shape_ww_chip_bad_bg, R.drawable.ic_chip_health, R.color.ww_rust_dark)
            EventSummary.Tone.TREATED -> Triple(R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_health, R.color.ww_saddle_dark)
            EventSummary.Tone.NEAR -> Triple(R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_warning, R.color.ww_saddle_dark)
            EventSummary.Tone.STATE -> Triple(R.drawable.shape_ww_chip_info_bg, R.drawable.ic_chip_cow, R.color.ww_ink)
            EventSummary.Tone.CLOSED -> Triple(R.drawable.shape_ww_chip_info_bg, R.drawable.ic_chip_check, R.color.ww_ink)
        }
        style(context, chip, background, icon, color)
        chip.text = when (item.tone) {
            //a suspected abortion waits for a check, it is not "not treated"
            EventSummary.Tone.PROBLEM ->
                if (item.event is SuspectedAbortion) context.getString(R.string.event_chip_awaiting, title)
                else context.getString(R.string.event_chip_untreated, title)
            EventSummary.Tone.TREATED -> context.getString(R.string.event_chip_treated, title)
            //a pregnancy with an expected day says how far the calving is (near it, or late, the chip is amber)
            EventSummary.Tone.NEAR, EventSummary.Tone.STATE -> pregnancyText(context, item.event, title, now)
            //a death and a pregnancy check are facts of a day, not something that was "closed": the name and the day
            EventSummary.Tone.CLOSED -> if (item.event is Death || item.event is com.israel.cowboyfriend.classes.PregnancyCheck) {
                context.getString(R.string.event_row_on_day, title, dayText(item.event.openedAt))
            } else {
                val days = EventSummary.daysSince(item.event.closedAt ?: now, now)
                when (days) {
                    0 -> context.getString(R.string.event_chip_closed_today, title)
                    1 -> context.getString(R.string.event_chip_closed_yesterday, title)
                    else -> context.getString(R.string.event_chip_closed_days, title, days)
                }
            }
        }
        //a closed event is quieter than an open one
        chip.alpha = if (item.tone == EventSummary.Tone.CLOSED) 0.75f else 1f
    }

    //gives [chip] the look and the text of a treatment: "vaccine · product · day"
    fun styleTreatment(context: Context, chip: TextView, treatment: Treatment) {
        style(context, chip, R.drawable.shape_ww_chip_info_bg, R.drawable.ic_chip_note, R.color.ww_ink)
        chip.text = context.getString(R.string.event_row_on_day, EventLabels.treatmentTitle(context, treatment), dayText(treatment.date))
    }

    /**
     * fills [container] with the short list of the edit window: the latest three things that happened to [cow] (open events first, then closed events
     * and treatments, see [EventSummary.recentItems]), one chip for each, or a quiet sentence when nothing was recorded. a tap on a line calls [onTap]
     */
    fun fillRecent(context: Context, container: android.view.ViewGroup, cow: Cow, now: Long, onTap: Runnable) {
        container.removeAllViews()
        val inflater = android.view.LayoutInflater.from(context)
        val recent = EventSummary.recentItems(cow, now, RECENT_ROWS)
        if (recent.isEmpty()) {
            val empty = inflater.inflate(R.layout.item_recent_row, container, false) as TextView
            style(context, empty, R.drawable.shape_ww_chip_info_bg, 0, R.color.ww_ink_soft)
            empty.setText(R.string.history_empty_cow)
            empty.alpha = 0.8f
            container.addView(empty)
            return
        }
        for (entry in recent) {
            val line = inflater.inflate(R.layout.item_recent_row, container, false) as TextView
            when (entry) {
                is EventSummary.Recent.OfEvent -> styleEvent(context, line, entry.item, now)
                is EventSummary.Recent.OfTreatment -> styleTreatment(context, line, entry.treatment)
            }
            line.setOnClickListener { onTap.run() }
            container.addView(line)
        }
    }

    //how many lines the short list of the edit window has
    private const val RECENT_ROWS = 3

    //the chip of an open event that is not a problem: a pregnancy with an expected day says how many days are left (or how late it is), any
    //other event is only its name
    private fun pregnancyText(context: Context, event: Event, title: String, now: Long): String {
        val days = (event as? Pregnancy)?.daysToCalving(now) ?: return title
        return when {
            days > 0 -> context.getString(R.string.event_chip_pregnancy_days, title, days)
            days == 0 -> context.getString(R.string.event_chip_pregnancy_today, title)
            else -> context.getString(R.string.event_chip_pregnancy_late, title, -days)
        }
    }

    //the last treatment, or the warning of a waiting time that has not ended (it comes first: the milk or the meat cannot be used)
    private fun showTreatment(context: Context, cow: Cow, chip: TextView, now: Long, openHistory: Runnable) {
        if (cow.isCorpse) {
            hide(chip)
            return
        }
        val withdrawal = EventSummary.activeWithdrawal(cow, now)
        val last = EventSummary.lastTreatment(cow)
        when {
            withdrawal != null -> {
                style(context, chip, R.drawable.shape_ww_chip_bad_bg, R.drawable.ic_chip_warning, R.color.ww_rust_dark)
                chip.text = context.getString(R.string.treatment_chip_withdrawal, dayText(EventSummary.withdrawalEnd(withdrawal) ?: now))
            }
            last != null -> {
                style(context, chip, R.drawable.shape_ww_chip_info_bg, R.drawable.ic_chip_note, R.color.ww_ink)
                chip.text = context.getString(R.string.treatment_chip_last, EventLabels.treatmentType(context, last.type), dayText(last.date))
            }
            else -> {
                hide(chip)
                return
            }
        }
        chip.setOnClickListener { openHistory.run() }
        chip.visibility = View.VISIBLE
    }

    //a day as dd/MM (the year is not needed on the card: a treatment is recent, a waiting time is near)
    private fun dayText(millis: Long): String = SimpleDateFormat("dd/MM", Locale.US).format(Date(millis))

    private fun hide(chip: TextView) {
        chip.visibility = View.GONE
        chip.setOnClickListener(null)
    }

    //one chip: the background, the icon in front (0 = none) and the color of the text and the icon
    private fun style(context: Context, chip: TextView, backgroundRes: Int, iconRes: Int, colorRes: Int) {
        val color = ContextCompat.getColor(context, colorRes)
        chip.setBackgroundResource(backgroundRes)
        chip.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        TextViewCompat.setCompoundDrawableTintList(chip, ColorStateList.valueOf(color))
        chip.setTextColor(color)
        chip.alpha = 1f
    }
}
