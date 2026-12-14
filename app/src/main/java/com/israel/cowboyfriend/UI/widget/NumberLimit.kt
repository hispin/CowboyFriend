package com.israel.cowboyfriend.UI.widget

/** what may be typed into a [NumberField], without the screen (so it is tested on its own) */
object NumberLimit {

    /** true when [text] can be the content of a field of [digitCount] digits and highest number [max]: empty, or digits within both */
    fun fits(text: String, digitCount: Int, max: Int): Boolean =
        text.isEmpty() || (text.length <= digitCount && text.all { it in '0'..'9' } && text.toInt() <= max)
}
