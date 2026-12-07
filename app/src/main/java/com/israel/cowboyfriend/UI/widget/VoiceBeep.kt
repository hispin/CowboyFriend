package com.israel.cowboyfriend.UI.widget

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler

/**
 * The beep that says "the microphone is ready": the user starts to speak after it, so the first word is not cut. it is as loud as the volume of the
 * media of the phone allows (the volume that the spoken questions use)
 */
object VoiceBeep {
    private const val TONE_MILLIS = 300
    //the tone is released only after it ended
    private const val RELEASE_MILLIS = 600L

    fun play(handler: Handler) {
        runCatching {
            val tone = ToneGenerator(AudioManager.STREAM_MUSIC, ToneGenerator.MAX_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_BEEP, TONE_MILLIS)
            handler.postDelayed({ tone.release() }, RELEASE_MILLIS)
        }
    }
}
