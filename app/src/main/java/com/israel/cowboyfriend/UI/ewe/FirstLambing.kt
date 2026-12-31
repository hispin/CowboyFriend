package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.View
import android.widget.EditText
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.viewmodel.AnimalDetails

/**
 * The plate at the top of a new lambing that is the first one of the ewe: her number and her breed, which are often fixed only then. they come filled with what is
 * saved. the screen of a lambing is only of the sheep app (the cattle app has the screen of a calf, CalfLambingDialogFragment), so this is too
 */
class FirstLambing(private val view: View, ewe: Mom?, saved: Bundle?) {

    //decided once, so an update from the server does not take the plate away while it is typed in
    private val shown = saved?.getBoolean(STATE_SHOWN) ?: (ewe != null && isFirst(ewe))
    val number: EditText = view.findViewById(R.id.etFirstLambingNumber)
    val breed = BreedField(
        view.findViewById(R.id.tvFirstLambingBreed), view.findViewById(R.id.llFirstLambingBreedOther), view.findViewById(R.id.etFirstLambingBreedOther),
        ewe?.breed, saved?.getInt(STATE_BREED)
    )

    init {
        view.findViewById<View>(R.id.llFirstLambing).visibility = if (shown) View.VISIBLE else View.GONE
        if (saved == null) number.setText(ewe?.number?.toString())
    }

    fun save(outState: Bundle) {
        outState.putBoolean(STATE_SHOWN, shown)
        outState.putInt(STATE_BREED, breed.place)
    }

    /** the details of [ewe] with what was typed here, null when the plate is not shown */
    fun details(ewe: Mom): AnimalDetails? = if (shown) AnimalDetails.of(ewe).copy(number = typedNumber(), breed = breed.value()) else null

    private fun typedNumber(): Int? = number.text.toString().trim().toIntOrNull()?.takeIf { it > 0 }

    companion object {
        /** no lambing is recorded and none is counted from before; an abortion is not a lambing */
        fun isFirst(ewe: Mom): Boolean = ewe.isHeifer()

        private const val STATE_SHOWN = "firstShown"
        private const val STATE_BREED = "firstBreed"
    }
}
