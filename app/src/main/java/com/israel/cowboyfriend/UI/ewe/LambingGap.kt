package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.species.Species
import kotlin.math.abs

/**
 * The warning on a new calving (a lambing) that is close to another one of the same mother (a ewe does not lamb again in less than about
 * 130 days, a cow does not calve again in less than about 300, so such a record is most probably a mistake of the number or of the date). it
 * only warns: the user can save anyway. the number of days is set in the settings (LambingGapSetting), by default the one of the app (Species)
 */
object LambingGap {

    const val DEFAULT_DAYS = Species.CALVING_GAP_DAYS
    const val MIN_DAYS = 30
    const val MAX_DAYS = 365
    //a tap on the minus or the plus of the settings
    const val STEP_DAYS = 5
    const val DAY_MILLIS = 86_400_000L

    private const val PREFS = "lambing_gap"
    private const val KEY_DAYS = "days"

    fun days(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_DAYS, DEFAULT_DAYS).coerceIn(MIN_DAYS, MAX_DAYS)

    fun setDays(context: Context, days: Int) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_DAYS, days.coerceIn(MIN_DAYS, MAX_DAYS)).apply()

    /** the day of the lambing of [ewe] that is nearest to [day] and less than [days] days from it (before or after it); null when there is none */
    fun nearLambing(ewe: Mom, day: Long, days: Int): Long? =
        near(ewe.calvings.filter { it.outcome != CalvingOutcome.ABORTED }.map { it.calvedAt } + listOfNotNull(ewe.lastCalvingAt), day, days)

    /** like [nearLambing], for a calf that is born alive: a living calving of the same day is the one that the calf joins (twins), not a mistake */
    fun nearForCalf(mother: Mom, born: Long, days: Int): Long? = if (joins(mother, born)) null else nearLambing(mother, born, days)

    /** true when a calf that was born alive on [born] is another one of a calving that is recorded already */
    fun joins(mother: Mom, born: Long): Boolean =
        mother.calvings.any { it.outcome == CalvingOutcome.ALIVE && abs(it.calvedAt - born) < Calving.SAME_CALVING_MILLIS }

    /** of [lambings], the nearest one to [day] that is less than [days] whole days from it; an abortion is not a lambing, so it is not given here */
    fun near(lambings: List<Long>, day: Long, days: Int): Long? =
        lambings.filter { daysBetween(it, day) < days }.minByOrNull { abs(it - day) }

    fun daysBetween(a: Long, b: Long): Long = abs(a - b) / DAY_MILLIS
}
