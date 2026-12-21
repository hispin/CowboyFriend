package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowLabels

/** The short texts about a lamb that more than one screen shows */
object LambText {

    //a young lamb is counted in days, then in months, and from two years in years
    private const val DAYS_UNTIL = 60
    private const val MONTHS_UNTIL = 24

    fun sexAndAge(context: Context, lamb: Cow): String =
        listOf(lamb.gender?.takeIf { CowLabels.genderIndex(it) >= 0 }?.let { CowLabels.genderLabel(context, it) } ?: context.getString(R.string.lamb_sex_unknown), age(context, lamb))
            .joinToString(" · ")

    private fun age(context: Context, lamb: Cow): String {
        val born = lamb.created_at ?: return context.getString(R.string.lamb_age_unknown)
        val now = System.currentTimeMillis()
        val days = EweCard.daysOpen(born, now)
        val months = LambCard.ageMonths(born, now)
        val years = EweCard.ageYears(born, now)
        val text = when {
            days == 0 -> return context.getString(R.string.lamb_born_today)
            days < DAYS_UNTIL -> context.resources.getQuantityString(R.plurals.ewe_open_days, days, days)
            months < MONTHS_UNTIL -> context.resources.getQuantityString(R.plurals.lamb_months, months, months)
            else -> context.resources.getQuantityString(R.plurals.ewe_age, years, years)
        }
        return context.getString(R.string.lamb_age, text)
    }

    /** how a lambing went, in a short word (the full names are in the form of the lambing) */
    fun howItWent(context: Context, difficulty: Int): String = context.getString(
        when (difficulty) {
            CalvingDifficulty.NONE -> R.string.ewe_went_easy
            CalvingDifficulty.EASY_PULL -> R.string.ewe_went_pull
            CalvingDifficulty.HARD_PULL -> R.string.ewe_went_hard
            CalvingDifficulty.CAESAREAN -> R.string.ewe_went_caesarean
            else -> R.string.ewe_went_position
        }
    )
}
