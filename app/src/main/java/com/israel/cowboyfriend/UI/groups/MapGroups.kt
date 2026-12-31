package com.israel.cowboyfriend.UI.groups

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.Pasture
import com.israel.cowboyfriend.classes.PastureLife
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import kotlin.math.ceil
import kotlin.math.max

/**
 * The groups on the map (a part of the map screen, in a file of its own): the plate of a grazing area says who is in it, and the popup of a tapped area
 * lists its groups (a tap opens the card of the group) and the animals that are there by themselves. see [PastureLife]
 */
class MapGroups(private val fragment: Fragment) {

    private val model by lazy { ViewModelProvider(fragment.requireActivity())[MyViewModelSupbase::class.java] }

    //the plates that were drawn, by their color and their lines
    private val plates = HashMap<String, Bitmap>()

    private fun lifeOf(areaId: String): PastureLife = PastureLife.of(areaId, model._cowsDetails.value.orEmpty(), model.groups.known())

    /** reads the groups, and runs [redraw] when what the plates of the areas say changes (the animals moved, or the groups did) */
    fun follow(redraw: () -> Unit) {
        var shown = ""
        fun check() {
            val now = model.map.pastures.value.orEmpty().joinToString("|") { lines(it).joinToString(",") }
            if (now == shown) return
            shown = now
            redraw()
        }
        model.groups.groups.observe(fragment.viewLifecycleOwner) { check() }
        model._cowsDetails.observe(fragment.viewLifecycleOwner) { check() }
        model.groups.dbGetGroups()
    }

    //the lines of the plate of an area: its name, then up to two of its groups with their numbers, and the animals that are there by themselves
    private fun lines(area: Pasture): List<String> {
        val life = lifeOf(area.id)
        val lines = arrayListOf(area.name)
        life.groups.take(PLATE_GROUPS).forEach { (group, count) -> lines.add(fragment.getString(R.string.map_group_line, group.name, count)) }
        val more = life.groups.size - PLATE_GROUPS
        if (more > 0) lines.add(fragment.getString(R.string.map_more_groups, more))
        if (life.alone.isNotEmpty()) lines.add(fragment.getString(R.string.map_alone, life.alone.size))
        return lines
    }

    /**
     * the plate on the middle of an area as a picture (so it also shows without a network): parchment with a border in [color], the name big and the rest
     * small, centered
     */
    fun plate(area: Pasture, color: Int): Bitmap {
        val lines = lines(area)
        val key = "$color|" + lines.joinToString("\n")
        plates[key]?.let { return it }
        val ctx = fragment.requireContext()
        val density = ctx.resources.displayMetrics.density
        val bold = ResourcesCompat.getFont(ctx, R.font.heebo_bold) ?: Typeface.DEFAULT_BOLD
        val paints = lines.indices.map { index ->
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = bold
                textSize = (if (index == 0) NAME_SP else LINE_SP) * density
                textAlign = Paint.Align.CENTER
                this.color = ContextCompat.getColor(ctx, if (index == 0) R.color.ww_ink else R.color.ww_saddle_dark)
            }
        }
        val padX = PAD_X_DP * density
        val padY = PAD_Y_DP * density
        val heights = paints.map { it.fontMetrics.descent - it.fontMetrics.ascent }
        var textWidth = 0f
        lines.forEachIndexed { index, line -> textWidth = max(textWidth, paints[index].measureText(line)) }
        val width = ceil(textWidth + padX * 2).toInt()
        val height = ceil(heights.sum() + padY * 2).toInt()
        val bitmap = createBitmap(width, height)
        val canvas = Canvas(bitmap)
        drawPlate(canvas, width, height, density, color)
        var top = padY
        lines.forEachIndexed { index, line ->
            canvas.drawText(line, width / 2f, top - paints[index].fontMetrics.ascent, paints[index])
            top += heights[index]
        }
        plates[key] = bitmap
        return bitmap
    }

    //the parchment and its border
    private fun drawPlate(canvas: Canvas, width: Int, height: Int, density: Float, color: Int) {
        val stroke = STROKE_DP * density
        val rect = RectF(stroke / 2, stroke / 2, width - stroke / 2, height - stroke / 2)
        val radius = RADIUS_DP * density
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = ContextCompat.getColor(fragment.requireContext(), R.color.ww_parchment)
        })
        canvas.drawRoundRect(rect, radius, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            this.color = color
        })
    }

    /** puts into the popup of an area its groups (a tap closes the popup with [close] and opens the card) and the animals that are there by themselves */
    fun fillPopup(popup: View, area: Pasture, close: () -> Unit) {
        val list = popup.findViewById<ViewGroup>(R.id.llPastureLife)
        list.removeAllViews()
        val inflater = LayoutInflater.from(list.context)
        val life = lifeOf(area.id)
        for ((group, count) in life.groups) {
            val row = inflater.inflate(R.layout.item_pasture_group, list, false) as TextView
            row.text = fragment.getString(R.string.map_group_row, group.name, count)
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(ChoiceChips.dot(row.context, group.color), null, null, null)
            row.setOnClickListener {
                close()
                openCard(group.id)
            }
            list.addView(row)
        }
        if (life.alone.isNotEmpty()) {
            val numbers = life.alone.sortedBy { it.number ?: Int.MAX_VALUE }.take(ALONE_SHOWN).joinToString(", ") { CowLabels.cowIdLabel(fragment.requireContext(), it) }
            val rest = if (life.alone.size > ALONE_SHOWN) "…" else ""
            val note = inflater.inflate(R.layout.item_pasture_alone, list, false) as TextView
            note.text = fragment.getString(R.string.map_alone_list, life.alone.size, numbers + rest)
            list.addView(note)
        }
    }

    private fun openCard(groupId: String) {
        val manager = fragment.requireActivity().supportFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(GroupCardDialogFragment.TAG) != null) return
        GroupCardDialogFragment.newInstance(groupId, fromMap = true).show(manager, GroupCardDialogFragment.TAG)
    }

    private companion object {
        const val PLATE_GROUPS = 2
        const val ALONE_SHOWN = 8
        const val NAME_SP = 13
        const val LINE_SP = 11
        const val PAD_X_DP = 8
        const val PAD_Y_DP = 3
        const val STROKE_DP = 2
        const val RADIUS_DP = 6
    }
}
