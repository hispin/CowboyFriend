package com.israel.cowboyfriend.UI.ewe

import android.content.res.ColorStateList
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.R

/**
 * The note button at the top of the card of a ewe or a lamb. without a note it is "+ note"; with one it looks like the tag "has a note" that the list had
 * (the speaker, on the light chip), so it is seen at once that there is a note, and a tap opens it and reads it aloud
 */
object NoteButton {

    fun show(button: TextView, comment: String?) {
        val context = button.context
        val has = !comment.isNullOrBlank()
        button.setText(if (has) R.string.has_comment else R.string.ewe_note_add)
        button.setBackgroundResource(if (has) R.drawable.shape_ww_chip_info_bg else R.drawable.shape_ewe_quiet)
        val color = ContextCompat.getColor(context, if (has) R.color.ww_ink else R.color.ww_saddle_dark)
        button.setTextColor(color)
        button.setCompoundDrawablesRelativeWithIntrinsicBounds(if (has) R.drawable.ic_chip_speaker else 0, 0, 0, 0)
        button.compoundDrawablePadding = context.resources.getDimensionPixelSize(R.dimen.ewe_note_icon_gap)
        button.compoundDrawableTintList = ColorStateList.valueOf(color)
    }
}
