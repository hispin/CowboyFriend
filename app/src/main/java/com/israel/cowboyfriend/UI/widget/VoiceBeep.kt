package com.israel.cowboyfriend.UI.widget

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.Log
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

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

    private const val SAMPLE_RATE = 44_100
    //low and warm notes (E and A), so the sound is soft and not sharp
    private const val LOW_HZ = 659.3
    private const val HIGH_HZ = 880.0
    private const val LOW_MILLIS = 190
    private const val HIGH_MILLIS = 380
    //a little under the loudest possible sample, so the speaker of the phone does not distort it
    private const val PEAK = 0.9 * Short.MAX_VALUE
    //each note comes in gently (35 milliseconds), fades away like a small bell (at its end it is about a third) and goes out smoothly
    private const val ATTACK_SAMPLES = SAMPLE_RATE * 35 / 1000
    private const val RELEASE_SAMPLES = SAMPLE_RATE * 90 / 1000
    private const val DECAY = 1.1
    //the chime is longer than the beep, and playing may start a little late: released well after its end
    private const val CHIME_RELEASE_MILLIS = 1500L

    /**
     * "start to speak" of the voice search: two soft notes that go up, longer than the beep, so it is noticed also out in the field. it is
     * as loud as the volume of the media of the phone
     */
    fun chime() {
        runCatching {
            val samples = note(LOW_HZ, LOW_MILLIS) + note(HIGH_HZ, HIGH_MILLIS)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(SAMPLE_RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * Short.SIZE_BYTES)
                .build()
            track.write(samples, 0, samples.size)
            track.play()
            //released on the main thread after it ended, also when the voice window was closed meanwhile
            Handler(Looper.getMainLooper()).postDelayed({ track.release() }, CHIME_RELEASE_MILLIS)
        }.onFailure { Log.w("VoiceBeep", "the start sound was not played", it) }
    }

    //one soft note of [hz] for [millis]
    private fun note(hz: Double, millis: Int): ShortArray {
        val count = SAMPLE_RATE * millis / 1000
        return ShortArray(count) { i ->
            val edge = smooth(i, ATTACK_SAMPLES) * smooth(count - 1 - i, RELEASE_SAMPLES)
            val level = edge * exp(-DECAY * i / count)
            (sin(2 * PI * hz * i / SAMPLE_RATE) * level * PEAK).toInt().toShort()
        }
    }

    //a rounded rise from 0 to 1 over [length] samples: no corner at its start or its end, which would be heard as a click
    private fun smooth(position: Int, length: Int): Double = 0.5 - 0.5 * cos(PI * min(position, length) / length)
}
