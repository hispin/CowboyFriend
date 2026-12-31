package com.israel.cowboyfriend.classes

import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.CowLabels

/** what a weaned young one is for when it stays young in the herd (Cow.weanedFor, the column weaned_for). without it, it moves on by its sex */
object WeanedFor {

    const val SALE = "sale"
    const val FATTENING = "fattening"

    /** the name of the purpose of [cow], or null when it has none to show: only a weaned one that is still a calf or a lamb has one */
    fun labelRes(cow: Cow): Int? {
        if (cow.weanedAt == null || CowLabels.typeIndex(cow.cowType) != CowLabels.TYPE_CALF) return null
        return when (cow.weanedFor) {
            SALE -> R.string.wean_sale
            FATTENING -> R.string.wean_fattening
            else -> null
        }
    }
}
