package com.israel.cowboyfriend.recorder

import android.Manifest
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.R

/** Asks for the microphone and the notification (once), and for the consent of Android to record the screen (every time, Android does not let it be skipped). */
class RecorderConsentActivity : AppCompatActivity() {

    private var sound = false

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        //asked from Android and not from the answer: a question that was closed gives an empty answer, also when the microphone was allowed before
        sound = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!sound) Toast.makeText(this, R.string.recorder_no_sound, Toast.LENGTH_LONG).show()
        val manager = getSystemService(MediaProjectionManager::class.java)
        //the whole screen, without the question "one app or everything"
        consent.launch(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            else manager.createScreenCaptureIntent()
        )
    }

    private val consent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == RESULT_OK && data != null) {
            ContextCompat.startForegroundService(this, RecorderService.startIntent(this, result.resultCode, data, sound))
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) return
        val asked = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) asked.add(Manifest.permission.POST_NOTIFICATIONS)
        permissions.launch(asked.toTypedArray())
    }
}
