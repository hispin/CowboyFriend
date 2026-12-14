package com.israel.cowboyfriend.UI

import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.NumberField
import com.israel.cowboyfriend.classes.Cow

/**
 * The number of the animal in the edit window of a cow: the field shows it, and the user can fix it (a tap opens the
 * number keyboard, see [NumberField]). the number stays as it was until the user changes it; [applyTo] puts the fixed number in the cow that
 * the window saves, and the save sends it to the server in the same request (see dbUpdateCowDetails)
 */
class EditNumberField(content: View, cow: Cow) {

    private val field = content.findViewById<NumberField>(R.id.odoEditNumber)
    private var number = cow.number

    init {
        field.setNumber(cow.number)
        field.onNumberChanged = { number = it }
    }

    //the field while the number is typed on the keyboard (the window keeps it above the keyboard), otherwise null
    fun typingView(): View? = field.takeIf { it.hasFocus() }

    //the fixed number goes to [cow] (a number of 0 is the field that was never set, so it is not a number)
    fun applyTo(cow: Cow) {
        number?.takeIf { it > 0 }?.let { cow.number = it }
    }
}
