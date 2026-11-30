package com.israel.cowboyfriend.UI.groups

import android.content.Context
import android.content.ContextWrapper
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The line of the card of an animal that says where it belongs, as plain text: "group · area" for an animal of a group, "pasture: area" for one without a
 * group. an animal that grazes apart from its group has its area in rust with "(apart)"
 */
object GroupLine {

    /** reads the groups and the areas, and runs [redraw] when what the cards show of them changes */
    fun follow(model: MyViewModelSupbase, owner: LifecycleOwner, redraw: () -> Unit) {
        var shown = ""
        fun check() {
            val now = model.groups.groups.value.orEmpty().joinToString { it.id + it.name + it.pastureId } + "|" +
                model.map.pastures.value.orEmpty().joinToString { it.id + it.name }
            if (now == shown) return
            shown = now
            redraw()
        }
        model.groups.groups.observe(owner) { check() }
        model.map.pastures.observe(owner) { check() }
        model.groups.dbGetGroups()
        model.map.dbGetPastures()
    }

    /** the line of [cow]; hidden while it has no group and no area (or their names are not known) */
    @JvmStatic
    fun showOnCard(context: Context, line: TextView, cow: Cow) {
        val model = if (cow.groupId == null && cow.pastureId == null) null else modelOf(context)
        val group = model?.groups?.groups?.value?.firstOrNull { it.id == cow.groupId }
        val text = model?.let { textOf(context, cow, group, it) }
        line.text = text
        line.visibility = if (text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    /**
     * the line of [cow] in the group [group] (null: no group); only the parts that are known. [named] false leaves the name of the group out (the card of
     * the group shows its members without it)
     */
    fun textOf(context: Context, cow: Cow, group: CowGroup?, model: MyViewModelSupbase, named: Boolean = true): CharSequence {
        val text = SpannableStringBuilder(group?.name?.takeIf { named }.orEmpty())
        val areaId = GroupRules.pastureOf(cow, group) ?: return text
        val area = model.map.pastures.value?.firstOrNull { it.id == areaId }?.name ?: return text
        if (text.isNotEmpty()) text.append(" · ")
        val apart = GroupRules.isApart(cow, group)
        val start = text.length
        //next to the name of a group the area is enough ("calving · north"): the line is short on the card
        text.append(when {
            apart -> context.getString(R.string.group_line_apart, area)
            group != null -> area
            else -> context.getString(R.string.cow_pasture_card, area)
        })
        if (apart) {
            text.setSpan(ForegroundColorSpan(ContextCompat.getColor(context, R.color.ww_rust_dark)), start, text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return text
    }

    //the view model of the screen that a context belongs to (the context of a view may wrap it)
    private fun modelOf(context: Context): MyViewModelSupbase? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is FragmentActivity) return ViewModelProvider(current)[MyViewModelSupbase::class.java]
            current = current.baseContext
        }
        return null
    }
}
