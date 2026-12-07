package com.israel.cowboyfriend.UI.animalform

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.widget.EditText
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.VoiceConfirmDialog
import com.israel.cowboyfriend.UI.widget.VoiceInputDialog
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.VoiceNumbers

/**
 * The voice of the form of an animal: the app speaks what it asks for ("choose a number of the cow"), then the in-app voice window listens and the answer
 * goes into the field (a number into the field of the number, a word into the list of the gender, a text into the comments). it is shared by the screen
 * of the calving and the screen of the added animal, and also gives [listen] to the window that chooses the mother. it must be created together with
 * the fragment (it registers the microphone permission and the system speech window), and the fragment calls [start] and [release].
 */
class VoiceController(private val fragment: Fragment, private val genderSpinner: () -> Spinner?) : TextToSpeech.OnInitListener {

    private var speech: TextToSpeech? = null
    private var speechReady = false

    //what is being asked now: the text of the question, the field that gets the answer, and whether the answer is a number or the gender
    private var question = ""
    private var target: EditText? = null
    private var isNumber = false
    private var isGender = false
    //the number of an animal: dictated until "end", then read back and confirmed by a yes
    private var confirmed = false

    //the open windows of the voice (closed with the screen)
    private var voiceWindow: VoiceInputDialog? = null
    private var confirmWindow: VoiceConfirmDialog? = null

    //what to do when the permission of the microphone is granted
    private var afterPermission: (() -> Unit)? = null

    private val micPermission = fragment.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            afterPermission?.invoke()
        } else {
            Toast.makeText(fragment.requireActivity(), R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
            if (afterPermission != null && target != null) openSystemVoiceWindow()
        }
        afterPermission = null
    }

    //the voice window of the system, used when the in-app one cannot be (no permission, no recognition service)
    private val systemSpeech = fragment.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val heard = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (!heard.isNullOrEmpty()) {
                val value = heard.firstNotNullOfOrNull { resolve(it) }
                if (value != null) apply(value) else notUnderstood(heard[0])
            }
        }
    }

    fun start() {
        speech = TextToSpeech(fragment.requireActivity(), this)
    }

    fun release() {
        //a window that listens must not stay after the screen
        voiceWindow?.close()
        confirmWindow?.close()
        speech?.stop()
        speech?.shutdown()
        speech = null
        speechReady = false
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            Log.e("TTS", "Initialization failed")
            return
        }
        //the voice speaks in the language chosen in the app
        val result = speech?.setLanguage(AppLanguage.speechLocale())
        if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
            Log.w("TTS", "the language of the app is not supported by the voice")
            return
        }
        speechReady = true
        speech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                //the window that listens opens only after a question that expects an answer, not after a plain message (an error)
                if (utteranceId == QUESTION_ID) startListening()
                if (utteranceId == CONFIRM_ID) listenForAnswer()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                Log.e("TTS", "Speech error: $utteranceId")
                if (utteranceId == CONFIRM_ID) listenForAnswer()
            }
        })
    }

    // ----- the questions of the form -----

    fun askNumber(text: String, field: EditText?) = ask(text, field, number = true, gender = false)

    /** the number of an animal: the window stays until "end" is said, then the number is read back and taken only after a yes */
    fun askAnimalNumber(text: String, field: EditText?) = ask(text, field, number = true, gender = false, confirm = true)

    fun askGender(text: String) = ask(text, null, number = false, gender = true)

    fun askText(text: String, field: EditText?) = ask(text, field, number = false, gender = false)

    private fun ask(text: String, field: EditText?, number: Boolean, gender: Boolean, confirm: Boolean = false) {
        confirmed = confirm
        question = text
        target = field
        isNumber = number
        isGender = gender
        val voice = speech
        if (voice == null || !speechReady) {
            //the voice cannot speak: the window that listens opens at once
            startListening()
            return
        }
        val params = Bundle().apply {
            putString(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, QUESTION_ID)
        }
        voice.speak(text, TextToSpeech.QUEUE_FLUSH, params, QUESTION_ID)
    }

    //speaks a plain message and does not open the window that listens
    fun speakMessage(text: String) {
        val params = Bundle().apply {
            putString(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
            putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, MESSAGE_ID)
        }
        speech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, MESSAGE_ID)
    }

    // ----- listening -----

    private fun startListening() {
        fragment.activity?.runOnUiThread {
            val context = fragment.context ?: return@runOnUiThread
            when {
                !SpeechRecognizer.isRecognitionAvailable(context) -> openSystemVoiceWindow()
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED -> {
                    afterPermission = { showVoiceWindow() }
                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                }
                else -> showVoiceWindow()
            }
        }
    }

    private fun showVoiceWindow() {
        val context = fragment.context ?: return
        if (confirmed) {
            showNumberWindow(context)
            return
        }
        val freeText = !isNumber && !isGender
        val bias = when {
            isGender -> (1 until (genderSpinner()?.adapter?.count ?: 0)).mapNotNull { genderSpinner()?.adapter?.getItem(it)?.toString() }
            isNumber -> (0..9).map { it.toString() }
            else -> emptyList()
        }
        voiceWindow = VoiceInputDialog(
            context = context,
            prompt = question,
            freeText = freeText,
            biasStrings = bias,
            resolve = { resolve(it) },
            onResult = { apply(it) },
            onFailed = { notUnderstood(it) },
            //a number can be said digit after digit, so the dialog waits longer for the next digit
            patient = isNumber
        ).also { it.show() }
    }

    // ----- the number of an animal: said until "end", then confirmed -----

    private fun showNumberWindow(context: Context) {
        voiceWindow = VoiceInputDialog(
            context = context,
            prompt = question,
            freeText = true,
            biasStrings = (0..9).map { it.toString() },
            resolve = { VoiceNumbers.extractSpokenNumber(it) },
            onResult = { heard -> VoiceNumbers.extractSpokenNumber(heard)?.let { confirmNumber(it) } },
            onFailed = { notUnderstood(it) },
            endWords = END_WORDS,
            keepOpen = true
        ).also { it.show() }
    }

    //shows the number, reads it aloud, and then listens for a yes or a no; a no asks the number again
    private fun confirmNumber(number: String) {
        val context = fragment.context ?: return
        confirmWindow = VoiceConfirmDialog(context, number, onYes = { apply(number) }, onNo = { showVoiceWindow() }).also { it.show() }
        //a long number is read digit after digit, the way it is said
        val spoken = if (number.length >= DIGIT_BY_DIGIT_FROM) number.toList().joinToString(", ") else number
        val voice = speech
        if (voice == null || !speechReady) {
            listenForAnswer()
            return
        }
        val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, CONFIRM_ID) }
        voice.speak(fragment.getString(R.string.voice_confirm_say, spoken), TextToSpeech.QUEUE_FLUSH, params, CONFIRM_ID)
    }

    //the reading of the number ended (it runs on another thread): the microphone starts now, so it does not hear the voice of the app
    private fun listenForAnswer() {
        fragment.activity?.runOnUiThread { confirmWindow?.listen() }
    }

    private fun openSystemVoiceWindow() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_PROMPT, question)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
        }
        try {
            systemSpeech.launch(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(fragment.requireActivity(), R.string.voice_error, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * the in-app voice window for a free sentence (the window that chooses the mother uses it): it keeps listening, pauses are allowed, and it closes
     * when the last word of a sentence is one of [endWords] ("end" / "סוף"; the Hebrew recognizer may write "end" in Hebrew letters, so "אנד" counts too).
     * [onText] gets the whole text, [onFailed] gets what was heard when nothing usable was said
     */
    fun listen(prompt: String, endWords: List<String>, onText: (String) -> Unit, onFailed: (String?) -> Unit) {
        val context = fragment.context ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, R.string.voice_error, Toast.LENGTH_SHORT).show()
            return
        }
        val open = {
            VoiceInputDialog(
                context = context,
                prompt = prompt,
                freeText = true,
                biasStrings = (0..9).map { it.toString() },
                resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
                endWords = endWords,
                onResult = onText,
                onFailed = onFailed
            ).show()
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            open()
        } else {
            //no field is waiting for an answer here, so a refusal only shows the message
            target = null
            afterPermission = open
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // ----- the answer -----

    //turns a recognized sentence into the value that the field needs, or null when it is not a usable answer (noise, other people talking)
    private fun resolve(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return when {
            isNumber -> VoiceNumbers.extractNumber(trimmed)
            isGender -> findGender(trimmed)
            else -> trimmed
        }
    }

    //the option of the list of the gender (not the placeholder) that is in the sentence; the longest wins ("female" also contains "male")
    private fun findGender(text: String): String? {
        val adapter = genderSpinner()?.adapter ?: return null
        var found: String? = null
        for (i in 1 until adapter.count) {
            val option = adapter.getItem(i)?.toString() ?: continue
            if (option.isNotBlank() && text.contains(option, ignoreCase = true) && option.length > (found?.length ?: 0)) found = option
        }
        return found
    }

    private fun apply(value: String) {
        when {
            isNumber -> target?.setText(value)
            isGender -> selectGender(value)
            else -> target?.setText(value)
        }
    }

    //selects the gender that was said in the list, or says that it is not there
    private fun selectGender(value: String) {
        val spinner = genderSpinner()
        val adapter = spinner?.adapter
        var position = -1
        if (adapter != null) {
            for (i in 0 until adapter.count) {
                if (adapter.getItem(i)?.toString() == value) {
                    position = i
                    break
                }
            }
        }
        if (position >= 0) spinner?.setSelection(position) else speakMessage(fragment.getString(R.string.gender_not_found))
    }

    //nothing usable was recognized: the matching error is shown or spoken (nothing heard at all stays silent)
    private fun notUnderstood(heard: String?) {
        when {
            heard.isNullOrBlank() -> {}
            isNumber -> target?.error = fragment.getString(R.string.field_must_be_number)
            isGender -> speakMessage(fragment.getString(R.string.gender_not_found))
        }
    }

    private companion object {
        const val QUESTION_ID = "animal_form_question"
        const val MESSAGE_ID = "animal_form_message"
        const val CONFIRM_ID = "animal_form_confirm"
        //the words that end the dictation of a number (the Hebrew recognizer may write "end" in Hebrew letters)
        val END_WORDS = listOf("סוף", "end", "אנד")
        //from this many digits the number is read digit after digit
        const val DIGIT_BY_DIGIT_FROM = 4
    }
}
