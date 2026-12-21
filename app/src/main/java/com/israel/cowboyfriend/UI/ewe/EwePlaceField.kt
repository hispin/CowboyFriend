package com.israel.cowboyfriend.UI.ewe

import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY
import com.israel.cowboyfriend.services.LocationAnswer
import com.israel.cowboyfriend.services.ServiceFindSingleLocation

/**
 * The place in a form of the card (view_ewe_place: a lambing and the details of an animal), with the look of the screen of the added animal. it is searched only with a
 * tap, never by itself, because much is written at home; "cancel" takes the place off, also while it is searched. the form calls [save] and [stop]
 */
class EwePlaceField(private val fragment: Fragment) {

    private var place: Pair<Double, Double>? = null
    private var searching = false
    private var registered = false
    //draws the button, the icon and the line
    private var show = {}

    private val receiver = LocationAnswer({ latitude, longitude ->
        if (searching) {
            place = latitude to longitude
            searching = false
            show()
        }
    }) {
        //a place from before the search stays
        searching = false
        show()
    }

    /** the place to save, or null. when the form is saved before the answer came it is the last place that the phone knew, when it is recent */
    val value: Pair<Double, Double>?
        get() = (if (searching) EwePlace.ofPhone(fragment.requireContext()) else null) ?: place

    /** [saved] is the place that the form starts with */
    fun bind(view: View, state: Bundle?, saved: Pair<Double, Double>? = null) {
        place = if (state == null) saved else state.getDoubleArray(STATE_PLACE)?.let { it[0] to it[1] }
        bindLook(view)
        view.findViewById<View>(R.id.btnSaveLocation).setOnClickListener { if (!searching) search() }
        view.findViewById<View>(R.id.btnClearLocation).setOnClickListener {
            if (searching) endSearch()
            place = null
            show()
        }
        show()
        //the answer of a search may have come while the phone was turned
        if (state?.getBoolean(STATE_SEARCHING) == true) search()
    }

    private fun bindLook(view: View) {
        val button = view.findViewById<TextView>(R.id.btnSaveLocation)
        val clear = view.findViewById<View>(R.id.btnClearLocation)
        val icon = view.findViewById<ImageView>(R.id.ivLocationStatus)
        val line = view.findViewById<TextView>(R.id.tvLocationStatus)
        show = {
            val has = place != null
            button.setText(if (searching) R.string.load else R.string.save_location)
            icon.setImageResource(if (has) R.drawable.ic_location_saved else R.drawable.ic_location_unsaved)
            line.setText(if (has) R.string.location_saved else R.string.location_not_saved)
            line.setTextColor(ContextCompat.getColor(line.context, if (has) R.color.ww_turquoise_dark else R.color.ww_rust_dark))
            clear.visibility = if (has || searching) View.VISIBLE else View.GONE
        }
    }

    fun save(out: Bundle) {
        place?.let { out.putDoubleArray(STATE_PLACE, doubleArrayOf(it.first, it.second)) }
        out.putBoolean(STATE_SEARCHING, searching)
    }

    /** the view goes away: nobody waits for the answer any more. when the phone is only turned the search goes on */
    fun stop() {
        if (registered) runCatching { fragment.requireContext().unregisterReceiver(receiver) }
        registered = false
        show = {}
        if (searching && fragment.activity?.isChangingConfigurations != true) endSearch()
    }

    private fun search() {
        val context = fragment.requireContext()
        if (!registered) {
            ContextCompat.registerReceiver(context, receiver, IntentFilter(GET_CURRENT_SINGLE_LOCATION_KEY), ContextCompat.RECEIVER_NOT_EXPORTED)
            registered = true
        }
        //false: nothing started, and a message says why
        searching = ServiceFindSingleLocation.start(context)
        show()
    }

    private fun endSearch() {
        searching = false
        val context = fragment.context ?: return
        context.stopService(Intent(context, ServiceFindSingleLocation::class.java))
    }

    private companion object {
        const val STATE_PLACE = "place"
        const val STATE_SEARCHING = "placeSearching"
    }
}
