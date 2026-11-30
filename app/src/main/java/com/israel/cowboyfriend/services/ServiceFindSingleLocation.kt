package com.israel.cowboyfriend.services

import android.Manifest
//for the note to lint on startGetLocation
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
//for the permission check and the message of [start]
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY

/**
 * Finds the place of the phone once and tells the screens in a broadcast (the screens that wait for it register a [LocationAnswer] for
 * GET_CURRENT_SINGLE_LOCATION_KEY). it runs as a foreground service while it looks, and stops itself when it has the place. every search that started
 * ends with an answer: the place, or (after [TIMEOUT_MILLIS] without one, or when the place cannot be asked for) an answer without a place
 */
class ServiceFindSingleLocation : Service() {
    private lateinit var fusedLocationProviderClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private val handler = Handler(Looper.getMainLooper())
    //no place was found in time
    private val giveUp = Runnable { fail() }
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            super.onLocationResult(locationResult)
            val place = locationResult.locations.firstOrNull()
            if (place == null) {
                fail()
                return
            }
            Log.d(TAG, "get location")
            answer(answerIntent().putExtra(CURRENT_LOCATION_LATITUDE, place.latitude).putExtra(CURRENT_LOCATION_LONGITUDE, place.longitude))
        }
    }

    //only this app gets the answer (an explicit broadcast: the receivers of the screens are not exported)
    private fun answerIntent() = Intent(GET_CURRENT_SINGLE_LOCATION_KEY).setPackage(packageName)

    //tells the screens and ends the search
    private fun answer(intent: Intent) {
        handler.removeCallbacks(giveUp)
        sendBroadcast(intent)
        stopSelf()
    }

    //no place: the user is told, and the screens stop waiting
    private fun fail() {
        Toast.makeText(this, R.string.location_failed, Toast.LENGTH_LONG).show()
        answer(answerIntent())
    }

    //nobody binds to this service: it is only started
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        //the location permission was already checked by [start], the only way to this service
        startSysForeGround()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        fusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(this)
        Log.d(TAG, "onStartCommand")
        locationRequest = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 10000)
            .setIntervalMillis(0L)
            .setMinUpdateIntervalMillis(0L)
            .setMaxUpdates(1)
            .build()
        //a new request gets the whole time again
        handler.removeCallbacks(giveUp)
        handler.postDelayed(giveUp, TIMEOUT_MILLIS)
        startGetLocation()

        return START_NOT_STICKY
    }

    //lint does not see the check inside [hasPermission]
    @SuppressLint("MissingPermission")
    private fun startGetLocation() {
        try {
            //the approximate permission alone also gets a place (asking only for the exact one left the screens waiting for ever)
            if (!hasPermission(this)) {
                fail()
                return
            }
            fusedLocationProviderClient.requestLocationUpdates(
                locationRequest,
                locationCallback,
                Looper.getMainLooper()
            )
        } catch (exception: Exception) {
            Log.w(TAG, "the place was not asked for", exception)
            fail()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(giveUp)
        try {
            fusedLocationProviderClient.removeLocationUpdates(
                locationCallback
            )
        } catch (ex: Exception) {
            Log.w(TAG, "the place updates were not stopped", ex)
        }
    }

    //The system allows apps to call Context.startForegroundService() even while the app is in the background. However, the app must call that service's startForeground() method within five seconds after the service is created
    private fun startSysForeGround() {
        //the app starts from Android 8, so the notification channel is always needed
        val channel = NotificationChannel(
            NOTIFICATION_CHANNEL_ID,
            "Channel human readable title",
            NotificationManager.IMPORTANCE_DEFAULT
        )

        val manager = getSystemService(NOTIFICATION_SERVICE)
        if (manager is NotificationManager) {
            manager.createNotificationChannel(channel)
        }

        val notification = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentText("SG-Patrol is running")
            .setSmallIcon(R.mipmap.ic_app_notification)
            .build()

        startForeground(1, notification)
    }

    companion object {
        private const val TAG = "ServiceFindSingleLocation"
        private const val NOTIFICATION_CHANNEL_ID = "my_channel_01"
        //how long a search may take: the first place without a network (GPS only) can take most of a minute
        private const val TIMEOUT_MILLIS = 60_000L

        //false when the location is turned off in the settings of the phone: no place would ever come
        private fun isLocationOn(context: Context): Boolean {
            val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
            return LocationManagerCompat.isLocationEnabled(manager)
        }

        //the exact or the approximate place: either permission is enough for the service to run and to get a place
        private fun hasPermission(context: Context): Boolean =
            listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                .any { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }

        /**
         * the only way the screens start the search. from Android 14 a foreground service of type location that starts without a location
         * permission closes the app, so without it a message is shown instead; a message is shown also when the location of the phone is off.
         * false = nothing started: the screen must not wait for a place
         */
        fun start(context: Context?): Boolean {
            if (context == null) return false
            if (!hasPermission(context)) {
                Toast.makeText(context, R.string.location_permission_missing, Toast.LENGTH_LONG).show()
                return false
            }
            if (!isLocationOn(context)) {
                Toast.makeText(context, R.string.location_disabled, Toast.LENGTH_LONG).show()
                return false
            }
            return try {
                context.startForegroundService(Intent(context, ServiceFindSingleLocation::class.java))
                true
            } catch (e: IllegalStateException) {
                //the phone may not allow a foreground service at this moment (the app is resumed while the screen is still locked)
                Log.w(TAG, "the location service could not start now", e)
                false
            }
        }
    }
}
