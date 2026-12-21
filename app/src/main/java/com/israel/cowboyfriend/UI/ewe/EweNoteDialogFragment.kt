package com.israel.cowboyfriend.UI.ewe

import android.Manifest
import android.content.DialogInterface
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.VoiceInputDialog
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.COMMENT_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB

/**
 * The note of a ewe (or a lamb), from her card. she has one note (the one that is saved with the animal), so what is written already is shown and can be changed or
 * erased. a note that is there is read aloud when the screen opens ("play" reads it again), and a note can be said instead of typed: the words are added at its end
 * until "end" is said, like the note in the edit window of the list
 */
class EweNoteDialogFragment : EweFormDialogFragment() {

    private var speech: TextToSpeech? = null
    private var speechReady = false
    private var field: EditText? = null

    //the microphone is asked for once; when it is given the listening starts at once
    private val micPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dictate() else Toast.makeText(requireContext(), R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_note, container, false)
        bindHeader(view, getString(R.string.ewe_more_note))
        val field = view.findViewById<EditText>(R.id.etEweNote)
        this.field = field
        field.setText(animal()?.comment)
        view.findViewById<View>(R.id.btnEweNoteSave).setOnClickListener { save(it, field.text.toString().trim()) }
        view.findViewById<View>(R.id.btnEweNoteDictate).setOnClickListener { dictate() }
        val play = view.findViewById<View>(R.id.btnEweNoteSpeak)
        play.setOnClickListener { read() }
        //"play" is there only while there is something to read
        play.visibility = if (field.text.isNullOrBlank()) View.GONE else View.VISIBLE
        field.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                play.visibility = if (s.isNullOrBlank()) View.GONE else View.VISIBLE
            }
        })
        //only the first opening reads it (not a turn of the phone)
        startSpeech(readAtStart = savedInstanceState == null && !field.text.isNullOrBlank())
        return view
    }

    // ----- reading aloud -----

    private fun startSpeech(readAtStart: Boolean) {
        speech = TextToSpeech(requireContext()) { status ->
            if (status != TextToSpeech.SUCCESS) return@TextToSpeech
            //the voice speaks in the language chosen in the app
            val result = speech?.setLanguage(AppLanguage.speechLocale())
            speechReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
            if (readAtStart) read()
        }
    }

    private fun read() {
        val text = field?.text?.toString()?.trim().orEmpty()
        if (!speechReady || text.isEmpty()) return
        val params = Bundle().apply { putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, READ_ID) }
        speech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, READ_ID)
    }

    // ----- saying the note -----

    private fun dictate() {
        val context = context ?: return
        val target = field ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, R.string.voice_error, Toast.LENGTH_SHORT).show()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        //the reading stops, so the microphone does not hear it
        speech?.stop()
        hideKeyboard()
        VoiceInputDialog(
            context = context,
            prompt = getString(R.string.voice_prompt_comment),
            freeText = true,
            biasStrings = emptyList(),
            resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
            //it keeps listening (pauses are allowed) until the last word is "end"; the Hebrew recognizer often writes "end" in Hebrew letters
            endWords = listOf("סוף", "end", "אנד"),
            onResult = { text ->
                if (isAdded) {
                    val old = target.text.toString().trimEnd()
                    target.setText(if (old.isEmpty()) text else "$old $text")
                    target.setSelection(target.text.length)
                }
            },
            onFailed = { if (isAdded) Toast.makeText(context, R.string.ewe_note_not_heard, Toast.LENGTH_SHORT).show() }
        ).show()
    }

    // ----- saving -----

    private fun save(button: View, text: String) {
        val ewe = animal()
        if (ewe == null) {
            Toast.makeText(requireContext(), R.string.history_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        button.isEnabled = false
        speech?.stop()
        hideKeyboard()
        ewe.comment = text.ifEmpty { null }
        model().dbUpdateCowDetails(ewe, COMMENT_TYPE, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                if (!isAdded) return
                Toast.makeText(requireContext(), if (result == 1) R.string.ewe_note_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
                if (result == 1) dismiss() else button.isEnabled = true
            }
        })
    }

    //closing the screen stops the reading
    override fun onDismiss(dialog: DialogInterface) {
        speech?.stop()
        super.onDismiss(dialog)
    }

    override fun onDestroyView() {
        speech?.shutdown()
        speech = null
        speechReady = false
        field = null
        super.onDestroyView()
    }

    private companion object {
        const val READ_ID = "read_note"
    }
}
