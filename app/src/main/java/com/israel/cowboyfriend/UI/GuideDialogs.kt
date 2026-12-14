package com.israel.cowboyfriend.UI

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.Window
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.DialogSizing

/** the guide windows of the voice features (they were inside the cattle tour screen): a parchment card with a title, the steps and a close button */
object GuideDialogs {

    /** the guide of the voice search of cows (number, year, comma between cows, end word); [onClose] runs when it is closed */
    fun search(context: Context, onClose: () -> Unit = {}) =
        show(context, R.string.search_guide_title, R.string.search_guide_text, true, onClose)

    /** the guide of the dictation of a comment (pauses are allowed, say "end" / "סוף" to finish) */
    fun dictation(context: Context) = show(context, R.string.dictation_guide_title, R.string.dictation_guide_text, false) {}

    private fun show(context: Context, titleRes: Int, textRes: Int, longText: Boolean, onClose: () -> Unit) {
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_dictation_guide, null, false)
        content.findViewById<TextView>(R.id.tvGuideTitle).setText(titleRes)
        content.findViewById<TextView>(R.id.tvGuideText).setText(textRes)
        //a long guide gets a plate with a limited height that scrolls, so the close button always stays on the screen
        if (longText) {
            //in landscape the screen is short, so the plate is lower
            val plateFraction = if (DialogSizing.isLandscape(context)) 0.4f else 0.55f
            content.findViewById<View>(R.id.svGuide).layoutParams.height = (context.resources.displayMetrics.heightPixels * plateFraction).toInt()
        }
        val dialog = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.92f, null, 560)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnGuideClose).setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener { onClose() }
        dialog.show()
    }
}
