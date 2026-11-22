package com.israel.cowboyfriend.UI.animalform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY
import com.israel.cowboyfriend.services.ServiceFindSingleLocation

/**
 * The place of the animal in the form: the button asks the location service for the place of the phone, and the icon and the text next to it say
 * whether a place was saved (the numbers themselves are not shown). the fragment calls [onStart] and [onStop] so the receiver of the answer lives only
 * while the screen is shown.
 */
class LocationField(private val fragment: Fragment) {

    //the place that was found, null until the service answered
    var latitude: Double? = null
        private set
    var longitude: Double? = null
        private set

    private var button: Button? = null
    private var statusIcon: ImageView? = null
    private var statusText: TextView? = null
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != GET_CURRENT_SINGLE_LOCATION_KEY) return
            val lat = intent.extras?.getDouble(CURRENT_LOCATION_LATITUDE)
            val lon = intent.extras?.getDouble(CURRENT_LOCATION_LONGITUDE)
            if (lat != null && lon != null) {
                latitude = lat
                longitude = lon
                button?.setText(R.string.save_location)
                show(true)
            } else {
                Toast.makeText(context, R.string.location_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    fun bind(saveButton: Button, icon: ImageView, text: TextView) {
        button = saveButton
        statusIcon = icon
        statusText = text
        saveButton.setOnClickListener {
            saveButton.setText(R.string.load)
            fragment.activity?.startForegroundService(Intent(fragment.context, ServiceFindSingleLocation::class.java))
        }
        show(false)
    }

    fun onStart() {
        val activity = fragment.activity ?: return
        if (registered) return
        ContextCompat.registerReceiver(activity, receiver, IntentFilter(GET_CURRENT_SINGLE_LOCATION_KEY), ContextCompat.RECEIVER_NOT_EXPORTED)
        registered = true
    }

    fun onStop() {
        if (!registered) return
        runCatching { fragment.activity?.unregisterReceiver(receiver) }
        registered = false
    }

    //the animal was saved: the next one needs its own place
    fun reset() {
        latitude = null
        longitude = null
        button?.setText(R.string.save_location)
        show(false)
    }

    //the icon and the text say whether the place was saved
    private fun show(saved: Boolean) {
        val context = fragment.context ?: return
        statusIcon?.setImageResource(if (saved) R.drawable.ic_location_saved else R.drawable.ic_location_unsaved)
        statusText?.setText(if (saved) R.string.location_saved else R.string.location_not_saved)
        statusText?.setTextColor(ContextCompat.getColor(context, if (saved) R.color.ww_turquoise_dark else R.color.ww_rust_dark))
        if (saved) {
            statusIcon?.apply {
                scaleX = 0.6f
                scaleY = 0.6f
                animate().scaleX(1f).scaleY(1f).setDuration(250).start()
            }
        }
    }

}
