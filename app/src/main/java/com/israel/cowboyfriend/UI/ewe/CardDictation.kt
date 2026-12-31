package com.israel.cowboyfriend.UI.ewe

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.speech.SpeechRecognizer
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.VoiceInputDialog

/**
 * Saying a text instead of typing it, in the windows of a card and the ones that it opens: the microphone permission and the voice window, the same as
 * the note of the edit window. make it as a field of the screen, so the permission can be asked
 */
class CardDictation(private val host: Fragment) {

    //the field that waits for the permission, and how it is said
    private var waiting: Said? = null

    //[short]: a few words (a product, a part of the body) that take the place of what is there; else a note, that is added to it
    private data class Said(val field: EditText, val short: Boolean, val prompt: String?)

    private val permission = host.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val said = waiting
        waiting = null
        if (granted) said?.let { listen(it) }
        else host.context?.let { Toast.makeText(it, R.string.voice_permission_denied, Toast.LENGTH_SHORT).show() }
    }

    /** listens, and adds what was said at the end of [field] */
    fun into(field: EditText) = listen(Said(field, short = false, prompt = null))

    /**
     * puts a microphone inside [field], at its end, and gives it back; null in an app without voice in the cards (card_has_voice). a [short] field takes what was
     * said instead of its text, and the window closes by itself; a note is added to, until "end" is said. [prompt] is the title of the window
     */
    fun button(field: EditText, short: Boolean, prompt: String? = null): View? {
        if (!field.resources.getBoolean(R.bool.card_has_voice)) return null
        val density = field.resources.displayMetrics.density
        val width = (BUTTON_DP * density).toInt()
        //the field moves into a frame that takes its place, and the microphone lies over its end
        val parent = field.parent as ViewGroup
        val index = parent.indexOfChild(field)
        val place = field.layoutParams
        parent.removeViewAt(index)
        val frame = FrameLayout(field.context)
        parent.addView(frame, index, place)
        frame.addView(field, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, place.height))
        field.setPaddingRelative(field.paddingStart, field.paddingTop, field.paddingEnd + width, field.paddingBottom)
        val button = ImageView(field.context).apply {
            setImageResource(R.drawable.ic_ewe_mic)
            setColorFilter(ContextCompat.getColor(context, R.color.ww_saddle_dark))
            scaleType = ImageView.ScaleType.CENTER
            contentDescription = context.getString(R.string.ewe_note_dictate)
            setOnClickListener { listen(Said(field, short, prompt)) }
        }
        frame.addView(button, FrameLayout.LayoutParams(width, (HEIGHT_DP * density).toInt(), Gravity.END or Gravity.CENTER_VERTICAL))
        return button
    }

    private fun listen(said: Said) {
        val field = said.field
        val context = host.context ?: return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            Toast.makeText(context, R.string.voice_error, Toast.LENGTH_SHORT).show()
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            waiting = said
            permission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(field.windowToken, 0)
        VoiceInputDialog(
            context = context,
            prompt = said.prompt ?: field.hint?.toString()?.takeIf { said.short } ?: context.getString(R.string.voice_prompt_comment),
            freeText = true,
            biasStrings = emptyList(),
            resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
            //a note keeps listening (pauses are allowed) until the last word is "end"
            endWords = if (said.short) emptyList() else listOf("סוף", "end", "אנד"),
            onResult = { text ->
                val old = field.text.toString().trimEnd()
                field.setText(if (said.short || old.isEmpty()) text else "$old $text")
                field.setSelection(field.text.length)
            },
            onFailed = { Toast.makeText(context, R.string.ewe_note_not_heard, Toast.LENGTH_SHORT).show() }
        ).show()
    }

    private companion object {
        const val BUTTON_DP = 40
        const val HEIGHT_DP = 42
    }
}
