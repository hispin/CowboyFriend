package com.israel.cowboyfriend.UI.animalform

import android.view.View
import android.widget.EditText
import android.widget.Toast
import androidx.core.widget.doAfterTextChanged
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.OdometerNumberView
import com.israel.cowboyfriend.classes.Weighings

/**
 * the input of a weight (the layout view_weight_input inside [root]): the odometer shows and edits the hidden field, and the microphone asks with the
 * voice of the screen ([voice]) and writes the answer into the field, like the other numbers of the forms. a number above the limit is refused
 */
class WeightField(root: View, voice: VoiceController) {

    private val input: EditText = root.findViewById(R.id.etWeight)

    init {
        val odometer = root.findViewById<OdometerNumberView>(R.id.odoWeight)
        odometer.onNumberChanged = { input.setText(it.toString()) }
        input.doAfterTextChanged { typed ->
            val number = typed?.toString()?.toIntOrNull()
            if (number != null && number > Weighings.MAX_KG) {
                //heard wrong, or a weight that no animal has: the field is emptied, so a cut number is never saved
                Toast.makeText(root.context, R.string.weighing_invalid, Toast.LENGTH_LONG).show()
                input.setText("")
            } else {
                odometer.setNumber(number)
            }
        }
        root.findViewById<View>(R.id.ciWeight).setOnClickListener {
            voice.askNumber(root.context.getString(R.string.voice_prompt_weight), input)
        }
    }

    /** the number as it was entered; empty (or 0) when nothing was entered */
    val text: String get() = input.text.toString()

    fun clear() = input.setText("")
}
