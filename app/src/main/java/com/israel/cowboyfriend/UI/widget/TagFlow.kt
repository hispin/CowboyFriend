package com.israel.cowboyfriend.UI.widget

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.view.ViewGroup

/**
 * The tags of a card of the list, one after the other in lines, in the order of the layout; a hidden tag takes no room. it does the little that the card
 * needs in one pass, because it is measured for every card that comes in while the list is scrolled (the general Flow of ConstraintLayout was too slow)
 */
class TagFlow @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : ViewGroup(context, attrs) {

    private val gap = (GAP_DP * resources.displayMetrics.density).toInt()

    /** the tags (their ids) that are alone in the lines at the top: the rest begins in a new line under them */
    var ownLine: List<Int> = emptyList()
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val childWidth = MeasureSpec.makeMeasureSpec((width - paddingLeft - paddingRight).coerceAtLeast(0), MeasureSpec.AT_MOST)
        val childHeight = MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        for (i in 0 until childCount) getChildAt(i).let { if (it.visibility != View.GONE) it.measure(childWidth, childHeight) }
        val height = place(width) { _, _, _ -> } + paddingTop + paddingBottom
        setMeasuredDimension(width, resolveSize(height, heightMeasureSpec))
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val toLeft = layoutDirection == View.LAYOUT_DIRECTION_RTL
        place(r - l) { child, start, top ->
            val left = if (toLeft) r - l - paddingRight - start - child.measuredWidth else paddingLeft + start
            child.layout(left, paddingTop + top, left + child.measuredWidth, paddingTop + top + child.measuredHeight)
        }
    }

    //puts the tags in lines and gives the place of each (from the start side, whatever the direction is); returns the height of all the lines
    private inline fun place(width: Int, put: (child: View, start: Int, top: Int) -> Unit): Int {
        val room = width - paddingLeft - paddingRight
        val shown = (0 until childCount).map { getChildAt(it) }.filter { it.visibility != View.GONE }
        val (first, rest) = shown.partition { it.id in ownLine }
        var top = 0
        for (part in listOf(first, rest)) {
            var from = 0
            while (from < part.size) {
                var to = from
                var used = 0
                var high = 0
                while (to < part.size && (to == from || used + gap + part[to].measuredWidth <= room)) {
                    used += part[to].measuredWidth + if (to == from) 0 else gap
                    high = maxOf(high, part[to].measuredHeight)
                    to++
                }
                if (top > 0) top += gap
                var start = 0
                for (i in from until to) {
                    //a tag with a frame is higher than plain text: all are in the middle of their line
                    put(part[i], start, top + (high - part[i].measuredHeight) / 2)
                    start += part[i].measuredWidth + gap
                }
                top += high
                from = to
            }
        }
        return top
    }

    override fun generateLayoutParams(attrs: AttributeSet?): LayoutParams = LayoutParams(context, attrs)

    private companion object {
        const val GAP_DP = 8
    }
}
