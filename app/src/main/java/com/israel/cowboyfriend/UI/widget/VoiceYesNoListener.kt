package com.israel.cowboyfriend.UI.widget

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.YesNo

/**
 * Listens for one spoken yes or no, without a window of its own (the question is already on the screen, in the window of the voice marking, and was read
 * aloud). [onAnswer] gets true for a yes and false for a no as soon as it is heard; noise and other words are ignored and the listening starts again, a few
 * times, and then [onGiveUp] is called (the user can still use the buttons). [stop] must be called when the question is closed.
 */
class VoiceYesNoListener(
    context: Context,
    private val onAnswer: (Boolean) -> Unit,
    private val onGiveUp: () -> Unit,
    //called every time the microphone is ready to hear the answer
    private val onReady: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var stopped = true
    private var attempts = 0

    fun start() {
        stop()
        stopped = false
        attempts = 0
        recognizer = SpeechRecognizer.createSpeechRecognizer(appContext).also { it.setRecognitionListener(listener) }
        listen()
    }

    fun stop() {
        stopped = true
        handler.removeCallbacksAndMessages(null)
        recognizer?.apply {
            cancel()
            destroy()
        }
        recognizer = null
    }

    private fun listen() {
        if (stopped) return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, AppLanguage.speechTag())
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            //a short answer: it ends after a short silence
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 700L)
        }
        recognizer?.startListening(intent)
    }

    //an answer among the candidates ends the listening; true when there was one
    private fun decide(candidates: List<String>): Boolean {
        val answer = candidates.firstNotNullOfOrNull { YesNo.parse(it) } ?: return false
        if (stopped) return true
        stop()
        onAnswer(answer)
        return true
    }

    private fun retryOrGiveUp() {
        if (stopped) return
        attempts++
        if (attempts > MAX_RETRIES) {
            stop()
            onGiveUp()
        } else {
            handler.postDelayed({ listen() }, 300)
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            if (!stopped) onReady()
        }
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}

        //"yes" and "no" are short: the answer is taken as soon as it is heard, without waiting for the end of the sentence
        override fun onPartialResults(partialResults: Bundle?) {
            decide(partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())
        }

        override fun onResults(results: Bundle?) {
            if (!decide(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty())) retryOrGiveUp()
        }

        override fun onError(error: Int) {
            if (stopped) return
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> retryOrGiveUp()
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recognizer?.cancel()
                    handler.postDelayed({ listen() }, 500)
                }
                else -> {
                    stop()
                    onGiveUp()
                }
            }
        }
    }

    private companion object {
        //listening rounds without an answer before it gives up
        const val MAX_RETRIES = 3
    }
}
