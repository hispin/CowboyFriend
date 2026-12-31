package com.israel.cowboyfriend.UI.helper

import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ContextThemeWrapper
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.israel.cowboyfriend.R

/**
 * A choice of one thing that takes one short button and not a line of chips: the button shows what is chosen with an arrow, a tap opens the choices under it
 * (they scroll when there are many). [items] are like the ones of [ChoiceChips]; [textOf] is what the button says for the chosen position; [onChoose] gets
 * the position that the user chose
 */
class ChoiceMenu(
    private val button: TextView,
    private val items: List<ChoiceChips.Item>,
    private var chosen: Int,
    private val textOf: (Int) -> String = { items[it].label },
    //a question over the choices (null: none)
    private val heading: String? = null,
    private val onChoose: (Int) -> Unit
) {

    init {
        showChosen()
        button.setOnClickListener { open() }
    }

    /** writes the button again, when what [textOf] says changed */
    fun refresh() = showChosen()

    private fun showChosen() {
        button.text = button.context.getString(R.string.choice_menu, textOf(chosen))
    }

    private fun open() {
        val context = button.context
        val gap = (GAP_DP * context.resources.displayMetrics.density).toInt()
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.shape_ww_popup_bg)
            setPadding(gap, gap, gap, gap)
        }
        val wrap = ViewGroup.LayoutParams.WRAP_CONTENT
        val popup = PopupWindow(ScrollView(context).apply { addView(card) }, wrap, wrap, true)
        heading?.let { question ->
            card.addView(TextView(context).apply {
                text = question
                setTextColor(androidx.core.content.ContextCompat.getColor(context, R.color.ww_ink_soft))
                setPadding(gap, 0, gap, gap)
            })
        }
        items.forEachIndexed { position, item ->
            val row = TextView(ContextThemeWrapper(context, R.style.Ww_PastureChip), null, 0, R.style.Ww_PastureChip)
            row.text = item.label
            row.isSelected = position == chosen
            item.color?.let { row.setCompoundDrawablesRelativeWithIntrinsicBounds(ChoiceChips.dot(context, it), null, null, null) }
            row.setOnClickListener {
                popup.dismiss()
                chosen = position
                showChosen()
                onChoose(position)
            }
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, wrap).apply { if (position > 0) topMargin = gap })
        }
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        //the choices open right under the button, in its middle (and not from one of its sides), as wide as it at least
        val content = popup.contentView
        content.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val width = maxOf(content.measuredWidth, button.width)
        popup.width = width
        popup.showAsDropDown(button, (button.width - width) / 2, 0, Gravity.TOP or Gravity.LEFT)
    }

    private companion object {
        const val GAP_DP = 6
    }
}
