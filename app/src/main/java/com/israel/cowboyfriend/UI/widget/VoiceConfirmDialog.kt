package com.israel.cowboyfriend.UI.widget

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.speech.SpeechRecognizer
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.DialogSizing

/**
 * "Is this the number?": the window that comes after a number was said. it shows the number large, and after the app read it aloud ([listen] is
 * called then) it beeps and listens for a yes or a no; the buttons work all the time. nothing is taken without a yes: a no ([onNo]) asks the number
 * again, and closing the window leaves the field as it was
 */
class VoiceConfirmDialog(
    private val context: Context,
    private val value: String,
    private val onYes: () -> Unit,
    private val onNo: () -> Unit
) {
    private val handler = Handler(Looper.getMainLooper())
    private var dialog: Dialog? = null
    private var status: TextView? = null
    private var listener: VoiceYesNoListener? = null
    private var beeped = false

    fun show() {
        val view = LayoutInflater.from(context).inflate(R.layout.dialog_voice_input, null, false)
        view.findViewById<TextView>(R.id.tvVoicePrompt).setText(R.string.voice_confirm_title)
        view.findViewById<TextView>(R.id.tvVoicePartial).apply {
            text = value
            textSize = NUMBER_SP
        }
        status = view.findViewById<TextView>(R.id.tvVoiceStatus).apply { setText(R.string.voice_mark_status_speaking) }
        view.findViewById<View>(R.id.llVoiceAnswer).visibility = View.VISIBLE
        view.findViewById<View>(R.id.btnVoiceYes).setOnClickListener { answer(true) }
        view.findViewById<View>(R.id.btnVoiceNo).setOnClickListener { answer(false) }
        view.findViewById<View>(R.id.btnVoiceCancel).setOnClickListener { close() }

        dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(view)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.9f)
            window?.setDimAmount(0.55f)
            setCanceledOnTouchOutside(false)
            setOnCancelListener { close() }
            show()
        }
    }

    /** the number was read aloud: now the microphone listens for the answer (nothing happens when the window was closed meanwhile) */
    fun listen() {
        if (dialog == null || listener != null) return
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return
        listener = VoiceYesNoListener(
            context,
            onAnswer = { answer(it) },
            onGiveUp = { status?.setText(R.string.voice_mark_status_unclear) },
            onReady = {
                status?.setText(R.string.voice_mark_status_listening)
                if (!beeped) VoiceBeep.play(handler)
                beeped = true
            }
        ).also { it.start() }
    }

    /** closes the window without an answer */
    fun close() {
        listener?.stop()
        listener = null
        dialog?.setOnCancelListener(null)
        dialog?.dismiss()
        dialog = null
    }

    private fun answer(yes: Boolean) {
        if (dialog == null) return
        close()
        if (yes) onYes() else onNo()
    }

    private companion object {
        const val NUMBER_SP = 40f
    }
}
