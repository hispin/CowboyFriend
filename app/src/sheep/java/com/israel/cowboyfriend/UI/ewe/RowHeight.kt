package com.israel.cowboyfriend.UI.ewe

import android.text.TextUtils
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.TextView
import com.israel.cowboyfriend.R

/**
 * The same height for every row of the list of the flock, whatever it tells: the head (picture, number, stage) has a set height, and under it there is
 * always room for three lines - the state, "nursing" in its frame, and "not seen since". a row with less has empty room at its bottom; a row with more
 * leaves out what matters least ([LEAST_FIRST]), which is in the card of the animal
 */
object RowHeight {

    /** the last step of filling a row: all its texts and tags are already as they are shown. [numberSp] is the full size of the number */
    fun fix(card: View, numberSp: Float) {
        fixHead(card, numberSp)
        fixTags(card)
    }

    //a long number is written smaller and an animal may have no known stage: the head keeps the height that it has with a full number and one line of stage
    private fun fixHead(card: View, numberSp: Float) {
        val number = card.findViewById<TextView>(R.id.tvCowNum)
        val type = card.findViewById<TextView>(R.id.tvCowType)
        type.maxLines = 1
        type.ellipsize = TextUtils.TruncateAt.END
        val shownSize = number.textSize
        number.textSize = numberSp
        val texts = heightOf(number) + heightOf(type)
        number.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, shownSize)
        val photo = card.findViewById<View>(R.id.ivCowImg)
        setHeight(photo.parent as View, maxOf(photo.layoutParams.height, texts))
    }

    private fun fixTags(card: View) {
        val box = card.findViewById<View>(R.id.tvLastSeen).parent as View
        //"not seen since" is always plain text, so its height is that of a line; a frame adds its inner space above and below
        val line = heightOf(card.findViewById(R.id.tvLastSeen))
        val room = LINES * line + dp(card, 2 * FRAME_DP + (LINES - 1) * GAP_DP)
        val width = MeasureSpec.makeMeasureSpec(widthOf(card, box), MeasureSpec.EXACTLY)
        fun needed(): Int {
            box.measure(width, UNLIMITED)
            return box.measuredHeight
        }
        var height = needed()
        for (id in LEAST_FIRST) {
            if (height <= room) break
            val tag = card.findViewById<View>(id)
            if (tag.visibility != View.VISIBLE) continue
            tag.visibility = View.GONE
            height = needed()
        }
        //a very large font: better a higher row than a line that is cut
        setHeight(box, maxOf(room, height))
    }

    //the width that the tags have; a row that was not on the screen yet has no width, so it is worked out from the width of the list
    private fun widthOf(card: View, box: View): Int {
        if (box.width > 0) return box.width
        val resources = card.resources
        val margins = card.layoutParams as ViewGroup.MarginLayoutParams
        val inside = box.parent as View
        return resources.displayMetrics.widthPixels / resources.getInteger(R.integer.cow_list_columns) -
            margins.marginStart - margins.marginEnd - inside.paddingLeft - inside.paddingRight
    }

    private fun heightOf(line: TextView): Int {
        line.measure(UNLIMITED, UNLIMITED)
        return line.measuredHeight
    }

    private fun setHeight(view: View, height: Int) {
        if (view.layoutParams.height == height) return
        view.layoutParams = view.layoutParams.apply { this.height = height }
    }

    private fun dp(view: View, value: Int) = (value * view.resources.displayMetrics.density).toInt()

    private val UNLIMITED = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
    private const val LINES = 3
    //the space above (and below) the text inside a frame, and between the lines, as in item_cow.xml and Ww.StatusChip
    private const val FRAME_DP = 5
    private const val GAP_DP = 8
    //what is left out first when there is no room
    private val LEAST_FIRST = listOf(R.id.tvEarTagStatus, R.id.tvWithMomStatus, R.id.tvPending, R.id.tvMonNum)
}
