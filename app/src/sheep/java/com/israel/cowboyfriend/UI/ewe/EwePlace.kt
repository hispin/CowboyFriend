package com.israel.cowboyfriend.UI.ewe

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.classes.Cow

/** Where an injury, an attack or a death happened (the same rule as CowEventDialogs): the place of the phone in the last half hour, or where the animal was last seen */
object EwePlace {

    private const val RECENT_MILLIS = 30 * 60 * 1000L

    fun isAllowed(context: Context): Boolean = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

    /** the place of the phone in the last half hour, null when it is not known */
    @SuppressLint("MissingPermission")
    fun ofPhone(context: Context): Pair<Double, Double>? {
        if (!isAllowed(context)) return null
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        val last = manager.getProviders(true).mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time } ?: return null
        return if (System.currentTimeMillis() - last.time < RECENT_MILLIS) last.latitude to last.longitude else null
    }

    fun of(context: Context, animal: Cow): Pair<Double, Double>? {
        ofPhone(context)?.let { return it }
        val latitude = animal.latitude ?: return null
        return animal.longitude?.let { latitude to it }
    }
}
