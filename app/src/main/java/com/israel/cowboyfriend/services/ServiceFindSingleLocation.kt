package com.israel.cowboyfriend.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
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
 * Finds the place of the phone once and tells the screens in a broadcast (the screens that wait for it register a receiver for
 * GET_CURRENT_SINGLE_LOCATION_KEY). it runs as a foreground service while it looks, and stops itself when it has the place
 */
class ServiceFindSingleLocation : Service() {
    private lateinit var fusedLocationProviderClient: FusedLocationProviderClient
    private lateinit var locationRequest: LocationRequest
    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(locationResult: LocationResult) {
            super.onLocationResult(locationResult)
            val place = locationResult.locations.firstOrNull()
            if (place != null) {
                Log.d(TAG, "get location")
                val inn = Intent(GET_CURRENT_SINGLE_LOCATION_KEY)
                //only this app gets the place (an explicit broadcast: the receivers of the screens are not exported)
                inn.setPackage(packageName)
                inn.putExtra(CURRENT_LOCATION_LATITUDE, place.latitude)
                inn.putExtra(CURRENT_LOCATION_LONGITUDE, place.longitude)
                sendBroadcast(inn)
            }
            stopSelf()
        }
    }

    //nobody binds to this service: it is only started
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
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
        startGetLocation()

        return START_NOT_STICKY
    }

    private fun startGetLocation() {
        try {
            if (ContextCompat.checkSelfPermission(
                    this.applicationContext,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                fusedLocationProviderClient.requestLocationUpdates(
                    locationRequest,
                    locationCallback,
                    Looper.getMainLooper()
                )
            }
        } catch (exception: Exception) {
            Log.w(TAG, "the place was not asked for", exception)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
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

    private companion object {
        const val TAG = "ServiceFindSingleLocation"
        const val NOTIFICATION_CHANNEL_ID = "my_channel_01"
    }
}
