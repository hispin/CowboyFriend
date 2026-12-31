package com.israel.cowboyfriend.UI

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.DynamicDrawableSpan
import android.text.style.ForegroundColorSpan
import android.text.style.ImageSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.widget.TextViewCompat
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.groups.GroupBar
import kotlin.math.roundToInt

/** a row of a menu of the filter bar: its text, the number of animals (null: no number), a dot in a color (null: none), and whether it is shown now */
class MenuRow(val label: String, val count: Int?, val color: String?, val selected: Boolean, val onClick: () -> Unit)

/**
 * the bar of the filters of the list of the cows (it was inside the cattle tour screen): all, groups, calves, cows, bulls. "all" selects the filter at once;
 * calves, cows and bulls open a small menu with their kinds (see [CowFilter.optionsOf]) and "groups" one with the groups ([groups]); what is chosen is
 * the filter. the menu grows out of its segment with a pointer to it, its rows slide in one after the other, and each row shows how many animals it
 * has ([countOf]). [onSelect] gets the filter that the user chose. the segment of the filter that is shown is dark, and shows the chosen kind
 * (see [update])
 */
class CowFilterBar(
    root: View,
    private val countOf: (CowFilter) -> Int,
    private val groups: GroupBar? = null,
    private val onSelect: (CowFilter) -> Unit
) {

    private val chips: Map<FilterGroup, TextView> = mapOf(
        FilterGroup.ALL to root.findViewById(R.id.chipFilterAll),
        FilterGroup.GROUPS to root.findViewById(R.id.chipFilterGroups),
        FilterGroup.CALVES to root.findViewById(R.id.chipFilterCalves),
        FilterGroup.COWS to root.findViewById(R.id.chipFilterCows),
        FilterGroup.BULLS to root.findViewById(R.id.chipFilterBulls)
    )

    private val context: Context = root.context

    //the filter that the list opens with, and goes back to when a group is left
    private val first = firstFilter(context)

    //the own name of every segment and its padding above and below, as the layout gave them (a segment goes back to them, see showName)
    private val ownNames: Map<FilterGroup, CharSequence> = chips.mapValues { it.value.text }
    private val ownPadding = chips.getValue(FilterGroup.ALL).paddingTop

    //the filter that is shown now, for the check in the menu
    private var current = first
    //true during a search: no segment is chosen then
    private var searching = false
    //the animals of the list that is shown: how many were seen today, out of how many (see showCount)
    private var count: Pair<Int, Int>? = null
    private var menu: PopupWindow? = null
    //true while the menu fades out, so a second tap does nothing
    private var closing = false

    init {
        arrange()
        for ((group, chip) in chips) {
            //room for the name and the counter, so the bar keeps its height whichever segment is chosen
            chip.minHeight = context.dp(SEGMENT_HEIGHT_DP)
            chip.setOnClickListener {
                when (group) {
                    FilterGroup.ALL -> if (allHasMenu()) showMenu(listOf(CowFilter.ALL, CowFilter.UNMARKED).map { rowOf(it, it.labelRes) }, chip) else onSelect(CowFilter.ALL)
                    FilterGroup.GROUPS -> groups?.let { showMenu(it.rows(current == CowFilter.GROUP), chip) }
                    else -> {
                        val only = onlyOf(group)
                        if (only == null) showMenu(rowsOf(group), chip) else onSelect(only)
                    }
                }
            }
        }
        groups?.attach(onSelect = { onSelect(CowFilter.GROUP) }, onLeave = { onSelect(first) })
    }

    //the order of the segments, as the app names it (each app has its own values/filters.xml; an order that is as in the layout moves nothing)
    private fun arrange() {
        val order = context.getString(R.string.filter_order).split(",").map { chips.getValue(FilterGroup.valueOf(it)) }
        val bar = order.first().parent as ViewGroup
        if (order == (0 until bar.childCount).map { bar.getChildAt(it) }) return
        bar.removeAllViews()
        order.forEach { bar.addView(it) }
    }

    //the kinds of a segment as this app shows them: the calves by their sex and the steers only when there are any (see values/filters.xml)
    private fun kindsOf(group: FilterGroup): List<CowFilter> = CowFilter.menuOf(
        group, context.resources.getBoolean(R.bool.filter_calves_by_sex), context.resources.getBoolean(R.bool.filter_steers_only_if_any),
        countOf(CowFilter.STEER), current
    )

    //a segment with one kind only (the bulls while there are no steers) has no menu: a tap shows all of it
    private fun onlyOf(group: FilterGroup): CowFilter? =
        CowFilter.WHOLE_SEGMENTS.firstOrNull { it.group == group && kindsOf(group).size == 1 }

    //"all" has a menu only while there are animals that are not marked (or they are what is shown now), in an app that has them
    private fun allHasMenu(): Boolean = Unmarked.isOn(context) && (current == CowFilter.UNMARKED || countOf(CowFilter.UNMARKED) > 0)

    //the rows of the menu of the calves, the cows or the bulls. the filters by the pregnancy check are not in the menu of the cows itself (it was
    //too long): its last row opens their menu
    private fun rowsOf(group: FilterGroup): List<MenuRow> {
        //"all the ewes" is the first row, in an app that asks for it
        val whole = CowFilter.WHOLE_SEGMENTS.filter { it.group == group && context.resources.getBoolean(R.bool.filter_whole_segments) }
        val rows = (whole + kindsOf(group).filterNot { it in CowFilter.PREGNANCY_CHECKS }).map { rowOf(it, it.labelRes) }
        if (group != FilterGroup.COWS) return rows
        return rows + MenuRow(context.getString(R.string.filter_checks_menu), null, null, current in CowFilter.PREGNANCY_CHECKS) {
            showMenu(checkRows(), chips.getValue(FilterGroup.COWS))
        }
    }

    //the menu of the pregnancy check: its name (a tap goes back to the menu of the cows), and the filters with their short names
    private fun checkRows(): List<MenuRow> {
        val back = MenuRow(context.getString(R.string.filter_checks_back), null, null, false) {
            showMenu(rowsOf(FilterGroup.COWS), chips.getValue(FilterGroup.COWS))
        }
        return listOf(back) + CowFilter.PREGNANCY_CHECKS.map { filter ->
            rowOf(
                filter,
                when (filter) {
                    CowFilter.CHECK_PREGNANT -> R.string.check_result_pregnant
                    CowFilter.CHECK_EMPTY -> R.string.check_result_empty
                    CowFilter.CHECK_UNCLEAR -> R.string.check_result_unclear
                    else -> filter.labelRes
                }
            )
        }
    }

    //the row of a filter, with the number of its animals
    private fun rowOf(filter: CowFilter, nameRes: Int) =
        MenuRow(context.getString(nameRes), countOf(filter), null, filter == current) { onSelect(filter) }

    /**
     * only the segment of [filter] is dark; during a search ([searching]) none of them is. the dark segment of a menu (calves, cows, bulls) shows
     * the kind that was chosen ("pregnant") in place of its own name, so the user knows what the list holds, and under it the counter of [showCount]
     */
    fun update(filter: CowFilter, searching: Boolean) {
        current = filter
        this.searching = searching
        render()
        groups?.show(!searching && filter == CowFilter.GROUP)
    }

    /** how many of the animals of the list were seen today: an eye and "3/16" under the name of the chosen segment */
    fun showCount(seen: Int, total: Int) {
        count = seen to total
        render()
    }

    private fun render() {
        for ((group, chip) in chips) {
            val shown = !searching && group == current.group
            chip.isSelected = shown
            val hasMenu = if (group == FilterGroup.ALL) allHasMenu() else onlyOf(group) == null
            val kind = when {
                !shown || !hasMenu -> null
                current == CowFilter.UNMARKED -> chip.context.getString(current.labelRes)
                //the groups keep their own name: the chosen one is named by the line under the bar, so a long name does not swell the bar
                group == FilterGroup.ALL || group == FilterGroup.GROUPS -> null
                else -> chip.context.getString(current.labelRes)
            }
            //without a menu the name has no arrow
            val own = ownNames.getValue(group).let { if (group == FilterGroup.ALL && hasMenu) "$it\u00a0▾" else it }
            showName(chip, if (hasMenu) own else own.toString().removeSuffix("▾").trim(), kind, count.takeIf { shown })
        }
    }

    //the name of a segment: its own, or the chosen [kind] with the arrow of the menu, and the counter under it on the chosen segment. the segment with
    //a kind is wider than the others, and a long name takes two lines (with less room above and below, so the bar keeps its height)
    private fun showName(chip: TextView, own: CharSequence, kind: String?, seen: Pair<Int, Int>?) {
        //the space before the arrow does not break, so the arrow never stays alone on the second line
        val name = if (kind == null) own else kind + "\u00a0▾"
        val plain = kind == null && seen == null
        chip.text = if (seen == null) name else withCount(chip.context, name, kind != null, seen)
        chip.contentDescription = seen?.let { "$name, ${chip.context.getString(R.string.cows_count_seen, it.first, it.second)}" }
        chip.maxLines = if (plain) 1 else if (kind != null && seen != null) 3 else 2
        chip.includeFontPadding = plain
        val vertical = if (plain) ownPadding else chip.context.dp(CHOSEN_PADDING_DP)
        chip.setPaddingRelative(chip.paddingStart, vertical, chip.paddingEnd, vertical)
        val params = chip.layoutParams as LinearLayout.LayoutParams
        params.weight = if (kind == null) 1f else CHOSEN_WEIGHT
        chip.layoutParams = params
    }

    //the name and below it an eye and "3/16"; a chosen kind is written a little smaller, so it has room with the counter
    private fun withCount(ctx: Context, name: CharSequence, smallName: Boolean, seen: Pair<Int, Int>): CharSequence {
        val color = ContextCompat.getColor(ctx, R.color.ww_parchment)
        val text = SpannableStringBuilder(name)
        if (smallName) text.setSpan(RelativeSizeSpan(KIND_SIZE), 0, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.append("\n")
        val start = text.length
        ContextCompat.getDrawable(ctx, R.drawable.ic_chip_eye)?.mutate()?.let { eye ->
            eye.setTint(color)
            eye.setBounds(0, 0, ctx.dp(EYE_DP), ctx.dp(EYE_DP))
            text.append("e")
            text.setSpan(ImageSpan(eye, DynamicDrawableSpan.ALIGN_BASELINE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.append("\u00a0")
        }
        text.append(ctx.getString(R.string.search_count, seen.first, seen.second))
        text.setSpan(RelativeSizeSpan(COUNT_SIZE), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        text.setSpan(ForegroundColorSpan(color), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        return text
    }

    //turns the arrow of a segment and leaves the rest of its text (the counter and its eye) as it is
    private fun turnArrow(chip: TextView, from: Char, to: Char) {
        val index = chip.text.indexOf(from)
        if (index >= 0) chip.text = SpannableStringBuilder(chip.text).replace(index, index + 1, to.toString())
    }

    //the menu of a segment: a card with its rows, under the segment, with a small pointer to it
    private fun showMenu(rows: List<MenuRow>, anchor: TextView) {
        menu?.dismiss()
        closing = false
        val ctx = anchor.context
        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.shape_ww_popup_bg)
            setPadding(ctx.dp(10), ctx.dp(10), ctx.dp(10), ctx.dp(10))
        }
        val pointer = ImageView(ctx).apply { setImageResource(R.drawable.ic_menu_pointer) }
        val content = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        //the pointer lies on the top edge of the card (it covers the line of the edge where they meet)
        content.addView(pointer, LinearLayout.LayoutParams(ctx.dp(POINTER_WIDTH_DP), ctx.dp(POINTER_HEIGHT_DP)).apply {
            gravity = Gravity.LEFT
            bottomMargin = -ctx.dp(2)
        })
        pointer.translationZ = 1f
        //the card takes the width of its widest row (the width of the pointer alone would squeeze it)
        //a long menu (the cows) on a short screen scrolls
        val scroll = ScrollView(ctx).apply {
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(card, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        content.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val popup = PopupWindow(content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true)
        for (item in rows) {
            val row = menuRow(ctx, item)
            row.setOnClickListener { close(popup, content, item.onClick) }
            card.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (card.childCount > 0) topMargin = ctx.dp(6)
            })
        }
        popup.isOutsideTouchable = true
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.elevation = 0f
        //the app animates the menu itself
        popup.animationStyle = 0
        closeSoftlyOnOutsideTouch(popup, content)
        //the arrow of the segment points up while its menu is open (only the arrow is turned back, so a name that changed meanwhile stays)
        turnArrow(anchor, '▾', '▴')
        popup.setOnDismissListener { turnArrow(anchor, '▴', '▾') }
        menu = popup

        val pointerCenter = showUnder(popup, content, pointer, anchor)
        animateIn(content, card, pointerCenter)
        tap(anchor)
    }

    //under the segment, centered on it and inside the screen (a left-to-right gravity, whatever the language is); gives back where the middle of the
    //segment is inside the menu, and puts the pointer there
    private fun showUnder(popup: PopupWindow, content: View, pointer: View, anchor: View): Float {
        val ctx = anchor.context
        val screen = ctx.resources.displayMetrics
        val margin = ctx.dp(12)
        content.measure(
            View.MeasureSpec.makeMeasureSpec(screen.widthPixels, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(screen.heightPixels, View.MeasureSpec.AT_MOST)
        )
        val location = IntArray(2)
        anchor.getLocationOnScreen(location)
        val x = (anchor.width / 2 - content.measuredWidth / 2).coerceIn(margin - location[0], screen.widthPixels - margin - content.measuredWidth - location[0])
        val half = ctx.dp(POINTER_WIDTH_DP) / 2
        //the pointer stays off the round corners of the card
        val corner = ctx.dp(14)
        val center = (anchor.width / 2 - x).coerceIn(corner + half, (content.measuredWidth - corner - half).coerceAtLeast(corner + half))
        pointer.translationX = (center - half).toFloat()
        //not taller than the room under the segment (then the rows scroll)
        val room = popup.getMaxAvailableHeight(anchor, ctx.dp(1))
        if (content.measuredHeight > room) popup.height = room
        popup.showAsDropDown(anchor, x, ctx.dp(1), Gravity.TOP or Gravity.LEFT)
        return center.toFloat()
    }

    //the menu grows out of the pointer, and then the rows slide down into place one after the other with a small bounce (the system setting that
    //turns the animations off turns these off too)
    private fun animateIn(content: View, card: ViewGroup, pointerCenter: Float) {
        content.pivotX = pointerCenter
        content.pivotY = 0f
        content.alpha = 0f
        content.scaleX = START_SCALE_X
        content.scaleY = START_SCALE_Y
        content.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(OPEN_MILLIS).setInterpolator(DecelerateInterpolator(1.6f)).start()
        for (i in 0 until card.childCount) {
            val row = card.getChildAt(i)
            row.alpha = 0f
            row.translationY = -card.context.dp(10).toFloat()
            row.animate().alpha(1f).translationY(0f).setStartDelay(FIRST_ROW_MILLIS + i * NEXT_ROW_MILLIS).setDuration(ROW_MILLIS)
                .setInterpolator(OvershootInterpolator(1.4f)).start()
        }
    }

    //a short fade back towards the segment, then the menu is gone and [then] runs
    private fun close(popup: PopupWindow, content: View, then: () -> Unit = {}) {
        if (closing) return
        closing = true
        content.animate().alpha(0f).scaleX(END_SCALE).scaleY(END_SCALE).setDuration(CLOSE_MILLIS).withEndAction {
            popup.dismiss()
            then()
        }.start()
    }

    //a touch outside the menu closes it with the same fade (the back key closes it at once)
    @SuppressLint("ClickableViewAccessibility")
    private fun closeSoftlyOnOutsideTouch(popup: PopupWindow, content: View) {
        popup.setTouchInterceptor { _, event ->
            val outside = event.action == MotionEvent.ACTION_OUTSIDE || (event.action == MotionEvent.ACTION_DOWN &&
                (event.x < 0 || event.y < 0 || event.x > content.width || event.y > content.height))
            if (outside) close(popup, content)
            outside
        }
    }

    //the segment gives a little under the finger
    private fun tap(view: View) {
        view.animate().scaleX(PRESS_SCALE).scaleY(PRESS_SCALE).setDuration(PRESS_MILLIS).withEndAction {
            view.animate().scaleX(1f).scaleY(1f).setDuration(ROW_MILLIS).setInterpolator(OvershootInterpolator(2f)).start()
        }.start()
    }

    //a row of the menu: its text and how many animals it has. the one that is shown now is a dark label with a check, the others are sand labels (both
    //solid, nothing is see-through); a group has a dot in its color
    private fun menuRow(ctx: Context, item: MenuRow): LinearLayout {
        val selected = item.selected
        val textColor = ContextCompat.getColor(ctx, if (selected) R.color.ww_brass_light else R.color.ww_saddle_dark)
        val name = label(ctx, textColor, 16f).apply {
            text = item.label
            if (item.color != null && !selected) {
                compoundDrawablePadding = ctx.dp(8)
                setCompoundDrawablesRelativeWithIntrinsicBounds(com.israel.cowboyfriend.UI.helper.ChoiceChips.dot(ctx, item.color), null, null, null)
            }
            if (selected) {
                val check = ContextCompat.getDrawable(ctx, R.drawable.ic_chip_check)?.mutate()?.apply { setBounds(0, 0, ctx.dp(16), ctx.dp(16)) }
                compoundDrawablePadding = ctx.dp(8)
                setCompoundDrawablesRelative(check, null, null, null)
                TextViewCompat.setCompoundDrawableTintList(this, ColorStateList.valueOf(textColor))
            }
        }
        val count = item.count
        val badge = label(ctx, ContextCompat.getColor(ctx, if (selected) R.color.ww_iron else R.color.ww_brass_light), 13f).apply {
            text = count.toString()
            gravity = Gravity.CENTER
            minWidth = ctx.dp(26)
            minHeight = ctx.dp(22)
            setPadding(ctx.dp(7), 0, ctx.dp(7), 0)
            background = GradientDrawable().apply {
                cornerRadius = ctx.dp(11).toFloat()
                setColor(ContextCompat.getColor(ctx, if (selected) R.color.ww_brass_light else R.color.ww_saddle_dark))
            }
        }
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumWidth = ctx.dp(168)
            minimumHeight = ctx.dp(44)
            setPadding(ctx.dp(14), ctx.dp(6), ctx.dp(10), ctx.dp(6))
            setBackgroundResource(if (selected) R.drawable.shape_ww_menu_label_bg else R.drawable.shape_ww_chip_bg)
            //the ripple of a tap
            val ripple = TypedValue()
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)
            foreground = ContextCompat.getDrawable(ctx, ripple.resourceId)
            addView(name, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            //a row without a number (a new group) has no badge
            if (count != null) addView(badge, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = ctx.dp(12)
            })
            //a kind with no animals is quieter, but it can be chosen
            name.alpha = if (count == 0 && !selected) EMPTY_ALPHA else 1f
            badge.alpha = name.alpha
        }
    }

    //a bold text of the menu
    private fun label(ctx: Context, color: Int, sizeSp: Float) = TextView(ctx).apply {
        typeface = ResourcesCompat.getFont(ctx, R.font.heebo_bold) ?: Typeface.DEFAULT_BOLD
        textSize = sizeSp
        setTextColor(color)
    }

    private fun Context.dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    companion object {
        /** the filter that the list opens with, as the app names it in values/filters.xml */
        fun firstFilter(context: Context): CowFilter = CowFilter.valueOf(context.getString(R.string.filter_first))

        const val POINTER_WIDTH_DP = 22
        const val POINTER_HEIGHT_DP = 12
        const val START_SCALE_X = 0.85f
        const val START_SCALE_Y = 0.6f
        const val END_SCALE = 0.9f
        const val PRESS_SCALE = 0.92f
        const val EMPTY_ALPHA = 0.55f
        //the segment that shows a chosen kind: how much wider than the others it is, and its padding above and below
        const val CHOSEN_WEIGHT = 1.45f
        const val CHOSEN_PADDING_DP = 2
        //the height of a segment, the size of the eye, and the sizes of a chosen kind and of the counter next to the size of a name
        const val SEGMENT_HEIGHT_DP = 46
        const val EYE_DP = 13
        const val KIND_SIZE = 0.9f
        const val COUNT_SIZE = 0.86f
        const val OPEN_MILLIS = 200L
        const val CLOSE_MILLIS = 120L
        const val PRESS_MILLIS = 70L
        const val FIRST_ROW_MILLIS = 50L
        const val NEXT_ROW_MILLIS = 45L
        const val ROW_MILLIS = 230L
    }
}
