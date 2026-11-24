package com.israel.cowboyfriend.UI

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.TextViewCompat
import com.israel.cowboyfriend.R

/**
 * the bar of the filters of the list of the cows (it was inside the cattle tour screen): all, groups, calves, cows, bulls. "all" selects the filter at once;
 * "groups" does nothing for now; calves, cows and bulls open a small menu with their kinds (see [CowFilter.optionsOf]), and the kind that is chosen is
 * the filter. [onSelect] gets the filter that the user chose. the segment of the filter that is shown is dark (see [update])
 */
class CowFilterBar(root: View, private val onSelect: (CowFilter) -> Unit) {

    private val chips: Map<FilterGroup, TextView> = mapOf(
        FilterGroup.ALL to root.findViewById(R.id.chipFilterAll),
        FilterGroup.GROUPS to root.findViewById(R.id.chipFilterGroups),
        FilterGroup.CALVES to root.findViewById(R.id.chipFilterCalves),
        FilterGroup.COWS to root.findViewById(R.id.chipFilterCows),
        FilterGroup.BULLS to root.findViewById(R.id.chipFilterBulls)
    )

    //the filter that is shown now, for the check in the menu
    private var current = CowFilter.ALL
    private var menu: PopupWindow? = null

    init {
        for ((group, chip) in chips) {
            chip.setOnClickListener {
                when (group) {
                    FilterGroup.ALL -> onSelect(CowFilter.ALL)
                    //the groups are not built yet: a tap does nothing
                    FilterGroup.GROUPS -> Unit
                    else -> showMenu(group, chip)
                }
            }
        }
    }

    /** only the segment of [filter] is dark; during a voice search ([searching]) none of them is */
    fun update(filter: CowFilter, searching: Boolean) {
        current = filter
        for ((group, chip) in chips) chip.isSelected = !searching && group == filter.group && group != FilterGroup.GROUPS
    }

    //the menu of a segment: one row for each kind, under the segment; the kind that is shown now is dark with a check, the others are sand
    private fun showMenu(group: FilterGroup, anchor: View) {
        menu?.dismiss()
        val ctx = anchor.context
        val density = ctx.resources.displayMetrics.density
        val content = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.shape_ww_popup_bg)
            val pad = (10 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val popup = PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        for (filter in CowFilter.optionsOf(group)) {
            val row = menuRow(anchor, filter, filter == current)
            row.setOnClickListener {
                popup.dismiss()
                onSelect(filter)
            }
            content.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (content.childCount > 0) topMargin = (6 * density).toInt()
            })
        }
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = 0f
        menu = popup

        //under the segment, centered on it, and inside the screen (a left-to-right gravity, whatever the language is)
        val screen = ctx.resources.displayMetrics
        val margin = (12 * density).toInt()
        content.measure(
            View.MeasureSpec.makeMeasureSpec(screen.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screen.heightPixels, View.MeasureSpec.AT_MOST)
        )
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val x = (anchor.width / 2 - content.measuredWidth / 2).coerceIn(margin - location[0], screen.widthPixels - margin - content.measuredWidth - location[0])
        popup.showAsDropDown(anchor, x, (4 * density).toInt(), Gravity.TOP or Gravity.LEFT)
    }

    //a row of the menu: the kind that is shown now is a dark label with a check, the others are sand labels (both solid, nothing is see-through)
    private fun menuRow(anchor: View, filter: CowFilter, selected: Boolean): TextView {
        val ctx = anchor.context
        val density = ctx.resources.displayMetrics.density
        return TextView(ctx).apply {
            setText(filter.labelRes)
            typeface = ResourcesCompat.getFont(ctx, R.font.heebo_bold) ?: Typeface.DEFAULT_BOLD
            textSize = 16f
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            minWidth = (150 * density).toInt()
            minHeight = (44 * density).toInt()
            setPadding((14 * density).toInt(), (6 * density).toInt(), (16 * density).toInt(), (6 * density).toInt())
            compoundDrawablePadding = (8 * density).toInt()
            if (selected) {
                setBackgroundResource(R.drawable.shape_ww_menu_label_bg)
                setTextColor(ContextCompat.getColor(ctx, R.color.ww_brass_light))
                val size = (16 * density).toInt()
                val check = ContextCompat.getDrawable(ctx, R.drawable.ic_chip_check)?.mutate()?.apply { setBounds(0, 0, size, size) }
                setCompoundDrawablesRelative(check, null, null, null)
                TextViewCompat.setCompoundDrawableTintList(this, ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.ww_brass_light)))
            } else {
                setBackgroundResource(R.drawable.shape_ww_chip_bg)
                setTextColor(ContextCompat.getColor(ctx, R.color.ww_saddle_dark))
            }
        }
    }
}
