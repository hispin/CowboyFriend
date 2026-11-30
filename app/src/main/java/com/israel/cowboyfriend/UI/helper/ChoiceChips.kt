package com.israel.cowboyfriend.UI.helper

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Pasture

/**
 * A choice of one thing with small chips that wrap to more lines (a grazing area, a group, a kind, a color): one tap chooses, and the chosen chip is dark.
 * [clearable]: a second tap on the chosen chip goes back to the first one (the "no ..." chip). [selected] -1: no chip is chosen at first. [onChoose] gets
 * the position that the user chose
 */
class ChoiceChips(
    private val group: ViewGroup,
    items: List<Item>,
    selected: Int,
    private val clearable: Boolean = false,
    private val onChoose: (Int) -> Unit = {}
) {

    /** a chip: its text, and a dot in front of it in [color] (null: no dot); a chip of a color alone has an empty text */
    class Item(val label: String, val color: String? = null)

    /** the position of the chosen chip, -1 while none is */
    var chosen = -1
        private set

    init {
        group.removeAllViews()
        items.forEachIndexed { position, item -> group.addView(chip(item, position)) }
        show(selected.coerceIn(-1, items.size - 1))
    }

    //only the chip at [position] is chosen
    private fun show(position: Int) {
        chosen = position
        for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == position
    }

    private fun chip(item: Item, position: Int): TextView {
        val chip = TextView(group.context, null, 0, R.style.Ww_PastureChip)
        chip.text = item.label
        if (item.color != null) {
            chip.setCompoundDrawablesRelativeWithIntrinsicBounds(dot(group.context, item.color), null, null, null)
            //a chip of a color alone: the dot in its middle
            if (item.label.isEmpty()) chip.compoundDrawablePadding = 0
            if (item.label.isEmpty()) chip.contentDescription = group.context.getString(R.string.group_color_label) + " " + (position + 1)
        }
        chip.setOnClickListener {
            show(if (clearable && chosen == position) 0 else position)
            onChoose(chosen)
        }
        return chip
    }

    companion object {
        private const val DOT_DP = 12

        /** a small round mark in a color (a light ring keeps it visible on the dark chosen chip); a text that is not a color gets the usual one */
        fun dot(context: Context, color: String, sizeDp: Int = DOT_DP): GradientDrawable {
            val density = context.resources.displayMetrics.density
            val size = (sizeDp * density).toInt()
            return GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(runCatching { color.toColorInt() }.getOrDefault(Pasture.DEFAULT_COLOR.toColorInt()))
                setStroke(density.toInt().coerceAtLeast(1), ContextCompat.getColor(context, R.color.ww_parchment))
                setSize(size, size)
            }
        }
    }
}
