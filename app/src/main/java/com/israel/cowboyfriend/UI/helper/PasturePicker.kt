package com.israel.cowboyfriend.UI.helper

import android.content.Context
import android.content.ContextWrapper
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.offline.CowPasture
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.viewmodel.MapRepository
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The grazing area (pasture) of an animal on the screens: its choice in the screen of the added animal and in the edit window (small chips, one for every
 * area that was drawn on the map with its color there, after the chip "no area"; one tap chooses), and its line on the card. the areas come from [MapRepository]
 */
class PasturePicker private constructor(private val group: ViewGroup, private val ids: List<String?>) {

    //the position of the chosen chip (0 = "no area")
    private var chosen = 0

    /** the id of the chosen area, null for "no area" */
    val selectedId: String? get() = ids.getOrNull(chosen)

    //only the chip at [position] is chosen
    private fun choose(position: Int) {
        chosen = position
        for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == position
    }

    //one chip: the name, and in front of it a dot in the color of the area on the map; a second tap on a chosen area goes back to "no area"
    private fun chip(name: String, color: String?, position: Int): TextView {
        val chip = TextView(group.context, null, 0, R.style.Ww_PastureChip)
        chip.text = name
        if (color != null) chip.setCompoundDrawablesRelativeWithIntrinsicBounds(dot(group.context, color), null, null, null)
        chip.setOnClickListener { choose(if (chosen == position) 0 else position) }
        return chip
    }

    /** the edit window was saved: a choice that differs from what [cow] had is put on it and waits to be sent */
    fun applyTo(cow: Cow) {
        if (cow.pastureId == selectedId) return
        cow.pastureId = selectedId
        CowPasture.enqueue(OfflineHub.db, cow)
    }

    companion object {

        /**
         * fills the section of the area (section_pasture.xml) inside [root] with the known areas, [current] chosen. while no area was drawn the
         * chips are replaced by a sentence that says where areas are made. a [current] area that is not in the list (not read yet) stays a choice, so a
         * save does not erase it
         */
        fun bind(root: View, map: MapRepository?, current: String? = null): PasturePicker {
            val context = root.context
            val areas: List<Pasture> = map?.knownPastures().orEmpty().filter { !it.archived }
            //the choices in their order, each with its id, name and color: "no area", the areas, and an area of the animal that is not in the list
            val choices = ArrayList<Triple<String?, String, String?>>()
            choices.add(Triple(null, context.getString(R.string.cow_pasture_none), null))
            for (area in areas) choices.add(Triple(area.id, area.name, area.color))
            if (current != null && areas.none { it.id == current }) choices.add(Triple(current, context.getString(R.string.cow_pasture_unknown), null))
            val group = root.findViewById<ViewGroup>(R.id.cgPasture)
            val picker = PasturePicker(group, choices.map { it.first })
            group.removeAllViews()
            choices.forEachIndexed { position, (_, name, color) -> group.addView(picker.chip(name, color, position)) }
            picker.choose(choices.indexOfFirst { it.first == current }.coerceAtLeast(0))
            val empty = choices.size == 1
            group.visibility = if (empty) View.GONE else View.VISIBLE
            root.findViewById<View>(R.id.tvPastureEmpty).visibility = if (empty) View.VISIBLE else View.GONE
            return picker
        }

        //a small round mark in the color of an area (a light ring keeps it visible on the dark chosen chip); a text that is not a color gets the usual one
        private fun dot(context: Context, color: String): GradientDrawable {
            val density = context.resources.displayMetrics.density
            val size = (DOT_DP * density).toInt()
            return GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(runCatching { color.toColorInt() }.getOrDefault(Pasture.DEFAULT_COLOR.toColorInt()))
                setStroke(density.toInt().coerceAtLeast(1), ContextCompat.getColor(context, R.color.ww_parchment))
                setSize(size, size)
            }
        }

        private const val DOT_DP = 12

        /** reads the areas, and runs [redraw] when their names change (the cards show them) */
        fun followAreas(map: MapRepository, owner: LifecycleOwner, redraw: () -> Unit) {
            var shown: List<Pair<String, String>>? = null
            map.pastures.observe(owner) { areas ->
                val now = areas.map { it.id to it.name }
                if (now != shown) {
                    shown = now
                    redraw()
                }
            }
            map.dbGetPastures()
        }

        /** the line of the card: "pasture: name"; hidden while the animal has no area (or its name is not known) */
        @JvmStatic
        fun showOnCard(context: Context, line: TextView, cow: Cow) {
            val id = cow.pastureId
            val name = if (id == null) null else mapOf(context)?.pastures?.value?.firstOrNull { it.id == id }?.name
            if (name == null) {
                line.visibility = View.GONE
                return
            }
            line.text = context.getString(R.string.cow_pasture_card, name)
            line.visibility = View.VISIBLE
        }

        //the areas of the screen that a context belongs to (the context of a view may wrap it)
        private fun mapOf(context: Context): MapRepository? {
            var current: Context? = context
            while (current is ContextWrapper) {
                if (current is FragmentActivity) return ViewModelProvider(current)[MyViewModelSupbase::class.java].map
                current = current.baseContext
            }
            return null
        }
    }
}
