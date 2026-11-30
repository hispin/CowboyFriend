package com.israel.cowboyfriend.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY

/**
 * The receiver of the answer of [ServiceFindSingleLocation] for a screen that waits for a place: [found] gets the place, and [failed] is called when no
 * place was found, so the screen stops waiting (the message about it is shown by the service)
 */
class LocationAnswer(
    private val found: (latitude: Double, longitude: Double) -> Unit,
    private val failed: () -> Unit
) : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != GET_CURRENT_SINGLE_LOCATION_KEY) return
        //an answer without a place is a search that failed
        if (!intent.hasExtra(CURRENT_LOCATION_LATITUDE) || !intent.hasExtra(CURRENT_LOCATION_LONGITUDE)) {
            failed()
            return
        }
        found(intent.getDoubleExtra(CURRENT_LOCATION_LATITUDE, 0.0), intent.getDoubleExtra(CURRENT_LOCATION_LONGITUDE, 0.0))
    }
}
