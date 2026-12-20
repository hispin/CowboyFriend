package com.israel.cowboyfriend.adapter

import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow

/**
 * The last touch on a card of the list, that an app may have of its own (for example a lighter card). the app names its class in the text cow_card_look;
 * the text is empty in main, so an app that does not name one (the cattle app) shows the card as [MyCowAdapter] filled it
 */
interface CowCardLook {

    /** [card] was just filled with everything that is known about [cow] (a card is used again for another animal, so nothing stays from the last one) */
    fun apply(card: View, cow: Cow)

    companion object {
        private var look: CowCardLook? = null

        @JvmStatic
        fun applyTo(card: View, cow: Cow) {
            val name = card.context.getString(R.string.cow_card_look)
            if (name.isEmpty()) return
            val mine = look ?: (Class.forName(name).getDeclaredConstructor().newInstance() as CowCardLook).also { look = it }
            mine.apply(card, cow)
        }
    }
}
