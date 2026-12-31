package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.groups.GroupDialogs
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyEvents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The warning before a new calving is saved: it is close to another calving of the mother ([LambingGap]), or the mother is not recorded as pregnant. one
 * window at the most, and it only warns: "save anyway" saves, "back" leaves the screen as it was
 */
object GapWarning {

    /** a whole new calving of [mother] on [day] (all its young together): [save] runs at once when there is nothing to warn about, or after "save anyway" */
    fun checkCalving(context: Context, mother: Mom, day: Long, save: () -> Unit) {
        val near = LambingGap.nearLambing(mother, day, LambingGap.days(context))
        val pregnant = PregnancyEvents.isPregnant(mother)
        when {
            near != null -> askGap(context, near, day, pregnant, save)
            !pregnant -> ask(context, R.string.calving_not_pregnant_title, context.getString(R.string.calving_not_pregnant_message), save)
            else -> save()
        }
    }

    /**
     * for a calving that is recorded without the screen of a lambing, one calf at a time. an abortion is not checked: a cow can abort a few months after a
     * calving. a living calf that joins a calving of the same day (twins) is not checked either: the first one already ended the pregnancy
     */
    fun check(context: Context, mother: Cow?, outcome: CalvingOutcome, day: Long, save: () -> Unit) {
        val twin = mother is Mom && outcome == CalvingOutcome.ALIVE && LambingGap.joins(mother, day)
        if (mother !is Mom || outcome == CalvingOutcome.ABORTED || twin) save() else checkCalving(context, mother, day, save)
    }

    //[near] is the day of the other calving, [day] the day of the new one
    private fun askGap(context: Context, near: Long, day: Long, pregnant: Boolean, save: () -> Unit) {
        val date = SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(near))
        val between = LambingGap.daysBetween(near, day).toInt()
        //"0 days" reads badly: a calving on the same day says so
        val message = if (between == 0) context.getString(R.string.lambing_gap_same_day, date)
        else context.getString(R.string.lambing_gap_message, date, between, LambingGap.days(context))
        //both reasons are told in the same window
        ask(context, R.string.lambing_gap_title, if (pregnant) message else context.getString(R.string.calving_not_pregnant_too) + "\n" + message, save)
    }

    private fun ask(context: Context, title: Int, message: String, save: () -> Unit) =
        GroupDialogs.confirm(context, context.getString(title), message, context.getString(R.string.lambing_gap_yes), context.getString(R.string.lambing_gap_no)) { save() }
}
