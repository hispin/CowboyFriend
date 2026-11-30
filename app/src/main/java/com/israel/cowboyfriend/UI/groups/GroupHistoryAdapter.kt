package com.israel.cowboyfriend.UI.groups

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips

/**
 * The lines of the history of the groups: the day and the hour, what happened (with a dot in the color of its group), and for animals that moved their
 * numbers, which a tap on the line shows and hides. [open] holds the keys of the lines that show their numbers
 */
class GroupHistoryAdapter(private val open: MutableSet<String>) : ListAdapter<GroupHistoryAdapter.Line, GroupHistoryAdapter.Holder>(SAME) {

    /** a line: a key that stays the same for the same change, its texts, the color of its group (null: none) and the numbers ("" when it has none) */
    data class Line(val key: String, val time: String, val text: String, val color: String?, val numbers: String, val by: String)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_group_history, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val line = getItem(position)
        holder.time.text = if (line.by.isEmpty()) line.time else line.time + " · " + line.by
        holder.text.text = line.text
        holder.text.setCompoundDrawablesRelativeWithIntrinsicBounds(
            line.color?.let { ChoiceChips.dot(holder.text.context, it) }, null, null, null
        )
        showNumbers(holder, line)
        holder.itemView.isClickable = line.numbers.isNotEmpty()
        holder.itemView.setOnClickListener {
            if (line.numbers.isEmpty()) return@setOnClickListener
            if (!open.remove(line.key)) open.add(line.key)
            showNumbers(holder, line)
        }
    }

    //the numbers when the line is open, and a small arrow that says there are some
    private fun showNumbers(holder: Holder, line: Line) {
        val shown = line.numbers.isNotEmpty() && line.key in open
        holder.numbers.visibility = if (shown) View.VISIBLE else View.GONE
        holder.numbers.text = line.numbers
        holder.arrow.visibility = if (line.numbers.isEmpty()) View.INVISIBLE else View.VISIBLE
        holder.arrow.text = if (shown) "▴" else "▾"
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val time: TextView = view.findViewById(R.id.tvGroupHistoryTime)
        val text: TextView = view.findViewById(R.id.tvGroupHistoryText)
        val numbers: TextView = view.findViewById(R.id.tvGroupHistoryNumbers)
        val arrow: TextView = view.findViewById(R.id.tvGroupHistoryArrow)
    }

    private companion object {
        val SAME = object : DiffUtil.ItemCallback<Line>() {
            override fun areItemsTheSame(oldItem: Line, newItem: Line) = oldItem.key == newItem.key
            override fun areContentsTheSame(oldItem: Line, newItem: Line) = oldItem == newItem
        }
    }
}
