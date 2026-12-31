package com.israel.cowboyfriend.UI

import android.content.Context
import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import java.util.Calendar
import java.util.Locale

/**
 * An animal without a number. an app that asks for it (R.bool.unmarked_animals) calls it "not marked" wherever a number is written, lists these animals in
 * a filter of their own, and lets an animal be added without a number. in the other app the place of the number has "-", as always
 */
object Unmarked {

    @JvmStatic
    fun isOn(context: Context): Boolean = context.resources.getBoolean(R.bool.unmarked_animals)

    /** true when [animal] is shown as "not marked" in this app */
    @JvmStatic
    fun isShown(context: Context, animal: Cow): Boolean = animal.number == null && isOn(context)

    /** "not marked", by the sex of [animal]; "-" in an app without unmarked animals */
    @JvmStatic
    fun text(context: Context, animal: Cow): String {
        if (!isOn(context)) return "-"
        val female = animal is Mom || CowLabels.genderIndex(animal.gender) == 1
        return context.getString(if (female) R.string.unmarked_female else R.string.unmarked_male)
    }

    /** "not marked ’26": with the year of birth, which tells such animals apart. the year is to the left of the words in Hebrew */
    fun withYear(context: Context, animal: Cow): String {
        val born = animal.created_at
        if (!isOn(context) || born == null) return text(context, animal)
        val year = Calendar.getInstance().apply { timeInMillis = born }.get(Calendar.YEAR)
        return text(context, animal) + "\u00A0" + CowLabels.momLabelForScreen(String.format(Locale.US, "’%02d", year % 100))
    }

    /** the big number of a row or of a window: "№ 12", or "not marked" */
    @JvmStatic
    fun numberWithSign(context: Context, animal: Cow): String =
        if (isShown(context, animal)) text(context, animal)
        else context.getString(R.string.card_cow_number, animal.number?.toString() ?: "-")

    /** the line "+ add a number" of a card (view_card_add_number): only for a living animal without a number */
    fun bindAdd(card: View, animal: Cow, onAdd: () -> Unit) {
        card.findViewById<View>(R.id.tvCardAddNumber).apply {
            visibility = if (isShown(context, animal) && !animal.isCorpse) View.VISIBLE else View.GONE
            setOnClickListener { onAdd() }
        }
    }
}
