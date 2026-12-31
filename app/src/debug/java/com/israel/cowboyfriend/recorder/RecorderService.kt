package com.israel.cowboyfriend.recorder

import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.IntentCompat
import com.israel.cowboyfriend.R
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Records the screen (and the microphone) to an mp4 in Movies/ShepherdFriend of the gallery, until "stop" in the button or in the notification. */
@RequiresApi(Build.VERSION_CODES.Q)
class RecorderService : Service() {

    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var recorder: MediaRecorder? = null
    private var file: ParcelFileDescriptor? = null
    private var video: Uri? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_START && startedAt == null) start(intent) else finish()
        return START_NOT_STICKY
    }

    private fun start(intent: Intent) {
        val sound = intent.getBooleanExtra(EXTRA_SOUND, false)
        val data = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
        try {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            if (sound && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(), type)
            val shared = requireNotNull(
                getSystemService(MediaProjectionManager::class.java).getMediaProjection(intent.getIntExtra(EXTRA_CODE, Activity.RESULT_CANCELED), requireNotNull(data))
            )
            projection = shared
            //Android ended it: the phone was locked, or "stop sharing" was chosen
            shared.registerCallback(object : MediaProjection.Callback() {
                override fun onStop() = finish()
            }, Handler(Looper.getMainLooper()))
            record(shared, sound)
            startedAt = SystemClock.elapsedRealtime()
        } catch (e: Exception) {
            Log.e(TAG, "the recording did not start", e)
            finish()
        }
    }

    private fun record(shared: MediaProjection, sound: Boolean) {
        val screen = DisplayMetrics()
        @Suppress("DEPRECATION") getSystemService(WindowManager::class.java).defaultDisplay.getRealMetrics(screen)
        //the encoders want sizes that divide by 16
        val width = screen.widthPixels / SIZE_STEP * SIZE_STEP
        val height = screen.heightPixels / SIZE_STEP * SIZE_STEP
        val target = newVideo()
        val made = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(this) else @Suppress("DEPRECATION") MediaRecorder()
        recorder = made
        if (sound) made.setAudioSource(MediaRecorder.AudioSource.MIC)
        made.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        made.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        made.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        made.setVideoSize(width, height)
        made.setVideoFrameRate(FRAMES)
        made.setVideoEncodingBitRate(VIDEO_BITS)
        if (sound) {
            made.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            made.setAudioSamplingRate(SOUND_RATE)
            made.setAudioEncodingBitRate(SOUND_BITS)
        }
        made.setOutputFile(target.fileDescriptor)
        made.setOnErrorListener { _, _, _ -> finish() }
        made.prepare()
        display = shared.createVirtualDisplay(TAG, width, height, screen.densityDpi, DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, made.surface, null, null)
        made.start()
    }

    //the gallery does not show the video before it is complete (IS_PENDING)
    private fun newVideo(): ParcelFileDescriptor {
        val name = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(Date())
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "$name.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/ShepherdFriend")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values))
        video = uri
        return requireNotNull(contentResolver.openFileDescriptor(uri, "rw")).also { file = it }
    }

    /** Closes the video and saves it; called also when the start failed, and more than once (the end of the projection calls it again). */
    private fun finish() {
        val ran = startedAt != null
        startedAt = null
        val uri = video
        video = null
        val closed = ran && runCatching { recorder?.stop() }.onFailure { Log.e(TAG, "the video was not closed", it) }.isSuccess
        recorder?.release()
        recorder = null
        display?.release()
        display = null
        file?.close()
        file = null
        projection?.stop()
        projection = null
        if (uri != null) {
            if (closed) contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
            else contentResolver.delete(uri, null, null)
            Toast.makeText(this, if (closed) R.string.recorder_saved else R.string.recorder_failed, Toast.LENGTH_LONG).show()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (video != null) finish()
        super.onDestroy()
    }

    private fun notification() = NotificationCompat.Builder(this, CHANNEL).run {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.recorder_running), NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this@RecorderService, 0, stopIntent(this@RecorderService), PendingIntent.FLAG_IMMUTABLE)
        setSmallIcon(android.R.drawable.presence_video_online)
        setContentTitle(getString(R.string.recorder_running))
        setOngoing(true)
        setUsesChronometer(true)
        setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        addAction(0, getString(R.string.recorder_stop_action), stop)
        build()
    }

    companion object {
        private const val TAG = "ScreenRecorder"
        private const val CHANNEL = "screen_recorder"
        private const val NOTIFICATION_ID = 7301
        private const val ACTION_START = "start"
        private const val ACTION_STOP = "stop"
        private const val EXTRA_CODE = "code"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_SOUND = "sound"
        private const val SIZE_STEP = 16
        private const val FRAMES = 30
        private const val VIDEO_BITS = 5_000_000
        private const val SOUND_RATE = 44_100
        private const val SOUND_BITS = 128_000

        /** When the recording that runs now began (of elapsedRealtime); null when there is none. */
        @Volatile
        var startedAt: Long? = null
            private set

        fun startIntent(context: Context, code: Int, data: Intent, sound: Boolean): Intent = Intent(context, RecorderService::class.java)
            .setAction(ACTION_START).putExtra(EXTRA_CODE, code).putExtra(EXTRA_DATA, data).putExtra(EXTRA_SOUND, sound)

        fun stopIntent(context: Context): Intent = Intent(context, RecorderService::class.java).setAction(ACTION_STOP)
    }
}
