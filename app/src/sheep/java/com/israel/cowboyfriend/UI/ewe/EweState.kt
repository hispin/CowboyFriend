package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyChecks
import com.israel.cowboyfriend.classes.PregnancyEvents
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The state of a ewe now, one rule for her card and for her row in the list ("nursing" is apart, because it may come with a state). "empty" is written only when
 * a check found it: a ewe may be sold because of that word, so one that was not checked, or that the check was not clear about, says so
 */
enum class EweState(val color: Int) {
    DEAD(R.color.ww_ink), PREGNANT(R.color.ewe_add), EMPTY(R.color.ww_ink), UNCLEAR(R.color.ww_ink), NOT_CHECKED(R.color.ww_ink);

    fun text(context: Context, ewe: Mom): String = when (this) {
        DEAD -> context.getString(R.string.ewe_state_dead)
        PREGNANT -> PregnancyEvents.openPregnancy(ewe)?.expectedCalvingDate
            ?.let { context.getString(R.string.ewe_state_expected, SimpleDateFormat("dd/MM", Locale.US).format(Date(it))) }
            ?: context.getString(R.string.ewe_state_pregnant)
        EMPTY -> context.getString(R.string.ewe_state_empty)
        UNCLEAR -> context.getString(R.string.ewe_state_unclear)
        NOT_CHECKED -> context.getString(R.string.ewe_state_not_checked)
    }

    companion object {
        /** null when there is nothing to say: a young ewe or a nursing one that was not checked */
        fun of(ewe: Mom): EweState? {
            //the check of the present round: one from before her last lambing says nothing
            val check = PregnancyChecks.current(ewe)?.result
            return when {
                ewe.isCorpse -> DEAD
                PregnancyEvents.isPregnant(ewe) -> PREGNANT
                check == CheckResult.EMPTY -> EMPTY
                check == CheckResult.UNCLEAR -> UNCLEAR
                //a grown ewe that is neither pregnant nor nursing, as far as it was recorded
                CowFilter.EMPTY_COW.matches(ewe) -> NOT_CHECKED
                else -> null
            }
        }
    }
}
