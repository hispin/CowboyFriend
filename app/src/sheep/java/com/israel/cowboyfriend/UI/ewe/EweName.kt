package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels

/** How an animal is named in the cards of a ewe and of a lamb, and in their screens */
object EweName {

    /**
     * the number and the two digits of the year of birth ("12 ’24"), in the order of the list: the number first and the year after it in the direction of
     * the text, so in Hebrew the year is to the left of the number. the space between them does not break a line. only the number when the birth is unknown, "-" without a number
     */
    fun of(animal: Cow): String {
        val label = CowLabels.momLabel(animal.number, animal.created_at) ?: return "-"
        val year = label.substringAfter(' ', "")
        return if (year.isEmpty()) label else label.substringBefore(' ') + "\u00A0" + CowLabels.momLabelForScreen(year)
    }

    /** what it is and its number: "ewe 12 ’24", "lamb 90 ’26" (a male that is not a lamb by its stage) */
    fun title(context: Context, animal: Cow): String = when (animal) {
        is Mom -> context.getString(R.string.ewe_card_title, of(animal))
        is Calf -> context.getString(R.string.lamb_card_title, of(animal))
        else -> CowLabels.typeLabel(context, animal.cowType) + " " + of(animal)
    }
}
