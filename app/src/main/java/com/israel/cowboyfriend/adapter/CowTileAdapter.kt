package com.israel.cowboyfriend.adapter

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowIssues
import com.israel.cowboyfriend.global.CowLabels

/**
 * The grid of the quick mark: a small tile for every animal with its number and the last two digits of its birth year. what a tile shows is [Tile], made
 * from the animal ([Tile.of]); the list is compared tile by tile, so only the tiles that changed are drawn again (a tap marks an animal as seen and only
 * its tile, and the tile of its calf or mother, change). [onTap] marks the animal, [onLongTap] opens its window.
 */
class CowTileAdapter(
    private val onTap: (Int) -> Unit,
    private val onLongTap: (Int) -> Unit
) : ListAdapter<CowTileAdapter.Tile, CowTileAdapter.Holder>(DIFF) {

    /** what a tile shows: the animal (by its id), its name, and its state. a plain data class, so two tiles with the same content are equal */
    data class Tile(
        val id: Int,
        //the number and the year of birth ("12 ’24"), as it is named everywhere
        val label: String,
        val seenToday: Boolean,
        //its mother was seen today and it was not
        val momSeenCalfNot: Boolean,
        //it was seen and its mother was not / it is a mother whose calf was seen and she was not
        val calfSeenMomNot: Boolean,
        val momNotSeen: Boolean,
        val corpse: Boolean,
        //what the animal is, for the tiny icon in the corner of the tile: a position of [CowLabels] (the stages: calf, breeding calf, heifer, first-cow, cow, bull, steer), -1 when not known
        val typeIndex: Int
    ) {
        companion object {
            //null for an animal that has no id yet (one that was just added and was not sent)
            fun of(cow: Cow, now: Long = System.currentTimeMillis(), noNumber: String = "-"): Tile? {
                val id = cow.id ?: return null
                return Tile(
                    id = id,
                    label = CowLabels.momLabel(cow.number, cow.created_at) ?: noNumber,
                    seenToday = CowIssues.isSeenToday(cow, now),
                    momSeenCalfNot = cow.momSeenCalfNot,
                    calfSeenMomNot = cow.calfSeenMomNot,
                    momNotSeen = cow.momNotSeen,
                    corpse = cow.isCorpse,
                    typeIndex = CowLabels.typeIndex(cow.cowType)
                )
            }
        }
    }

    //the tile: the text (number and year, and the sign of its state) and the small letter of what the animal is, in the corner
    class Holder(root: View) : RecyclerView.ViewHolder(root) {
        val tile: TextView = root.findViewById(R.id.tvTile)
        val typeLetter: TextView = root.findViewById(R.id.tvTileType)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_cow_tile, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        val view = holder.tile
        val context = view.context
        //the year of birth is smaller and brown, like on the card
        view.text = CowLabels.styleMomYear(item.label, ContextCompat.getColor(context, R.color.ww_saddle))
        when {
            item.corpse -> style(view, context, R.drawable.shape_ww_chip_dead_bg, 0, 0, 0.45f)
            //seen, but its mother was not: it stays turquoise (it was seen) with a warning sign instead of the check
            item.seenToday && item.calfSeenMomNot -> style(view, context, R.drawable.shape_ww_chip_ok_bg, R.drawable.ic_chip_warning, R.color.ww_rust_dark, 1f)
            item.seenToday -> style(view, context, R.drawable.shape_ww_chip_ok_bg, R.drawable.ic_chip_check, R.color.ww_turquoise_dark, 1f)
            //a mother that was not seen while her calf was: amber with the warning sign
            item.momNotSeen -> style(view, context, R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_warning, R.color.ww_rust_dark, 1f)
            //its mother was seen and it was not: an amber tile with a small eye (the same sign as the chip of the card), explained above the grid
            item.momSeenCalfNot -> style(view, context, R.drawable.shape_ww_chip_warn_bg, R.drawable.ic_chip_eye, R.color.ww_saddle_dark, 1f)
            else -> style(view, context, R.drawable.shape_ww_chip_bg, 0, 0, 1f)
        }
        //the small letter of what the animal is (calf, first-time mother, cow, bull), faded with the tile of a dead animal
        val typeLetter = holder.typeLetter
        val letterRes = when (item.typeIndex) {
            CowLabels.TYPE_CALF -> R.string.tile_type_calf
            CowLabels.TYPE_FIRST_COW -> R.string.tile_type_first_cow
            CowLabels.TYPE_COW -> R.string.tile_type_cow
            CowLabels.TYPE_BULL -> R.string.tile_type_bull
            CowLabels.TYPE_STEER -> R.string.tile_type_steer
            CowLabels.TYPE_BREEDING_CALF -> R.string.tile_type_breeding_calf
            CowLabels.TYPE_HEIFER -> R.string.tile_type_heifer
            else -> 0
        }
        if (letterRes == 0) {
            typeLetter.visibility = View.GONE
        } else {
            typeLetter.setText(letterRes)
            typeLetter.alpha = if (item.corpse) 0.45f else 1f
            typeLetter.visibility = View.VISIBLE
        }
        view.setOnClickListener { onTap(item.id) }
        view.setOnLongClickListener {
            onLongTap(item.id)
            true
        }
    }

    private fun style(view: TextView, context: Context, backgroundRes: Int, iconRes: Int, tintRes: Int, alpha: Float) {
        view.setBackgroundResource(backgroundRes)
        view.alpha = alpha
        view.setCompoundDrawablesRelativeWithIntrinsicBounds(iconRes, 0, 0, 0)
        if (iconRes != 0) view.compoundDrawableTintList = android.content.res.ColorStateList.valueOf(ContextCompat.getColor(context, tintRes))
    }

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<Tile>() {
            override fun areItemsTheSame(old: Tile, new: Tile): Boolean = old.id == new.id
            override fun areContentsTheSame(old: Tile, new: Tile): Boolean = old == new
        }
    }
}
