package com.israel.cowboyfriend.UI

import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.OdometerNumberView
import com.israel.cowboyfriend.classes.Cow

/**
 * The number of the animal in the edit window of a cow: the odometer shows it, and the user can fix it (a tap on the middle of a digit opens the
 * number keyboard, see [OdometerNumberView]). the number stays as it was until the user changes it; [applyTo] puts the fixed number in the cow that
 * the window saves, and the save sends it to the server in the same request (see dbUpdateCowDetails)
 */
class EditNumberField(content: View, cow: Cow) {

    private val odometer = content.findViewById<OdometerNumberView>(R.id.odoEditNumber)
    private var number = cow.number

    init {
        odometer.setNumber(cow.number)
        odometer.onNumberChanged = { number = it }
    }

    //the odometer while the number is typed on the keyboard (the window keeps it above the keyboard), otherwise null
    fun typingView(): View? = odometer.takeIf { it.hasFocus() }

    //the fixed number goes to [cow] (a number of 0 is the odometer that was never set, so it is not a number)
    fun applyTo(cow: Cow) {
        number?.takeIf { it > 0 }?.let { cow.number = it }
    }
}
