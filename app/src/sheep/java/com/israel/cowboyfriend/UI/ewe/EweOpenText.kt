package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.Treatment
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The line under an event that is open: "since 12/12/26 · 5 days · not treated yet" (the card and the screen of the event show the same one) */
object EweOpenText {

    fun of(context: Context, event: Event, treatments: List<Treatment>): String {
        val days = EweCard.daysOpen(event.openedAt, System.currentTimeMillis())
        val last = treatments.filter { it.treats(event.id.orEmpty()) }.maxByOrNull { it.date }
        return listOf(
            context.getString(R.string.ewe_open_since, SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(event.openedAt))),
            if (days == 0) context.getString(R.string.ewe_open_today) else context.resources.getQuantityString(R.plurals.ewe_open_days, days, days),
            when {
                event is SuspectedAbortion -> context.getString(R.string.event_status_awaiting)
                last == null -> context.getString(R.string.ewe_open_untreated)
                else -> context.getString(R.string.ewe_open_treated_on, SimpleDateFormat("dd/MM", Locale.US).format(Date(last.date)))
            }
        ).joinToString(" · ")
    }
}
