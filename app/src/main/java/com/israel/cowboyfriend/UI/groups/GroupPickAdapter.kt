package com.israel.cowboyfriend.UI.groups

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R

/**
 * One of the two columns of the screen of a group: the animals to choose from, each with a "+" ([adds]), or the chosen ones, each with a "−". a row has only
 * the number with the year, and a small line under it (the other group of the animal). [onMove]: the button was tapped, the animal goes to the other column;
 * [onOpen]: the animal itself was tapped
 */
class GroupPickAdapter(private val adds: Boolean, private val onMove: (Int) -> Unit, private val onOpen: (Int) -> Unit) :
    RecyclerView.Adapter<GroupPickAdapter.Holder>() {

    /** a row: the id of the animal and its two lines (the second may be empty) */
    data class Row(val id: Int, val number: String, val note: String)

    private var rows: List<Row> = emptyList()

    fun show(next: List<Row>) {
        val before = rows
        val change = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = before.size
            override fun getNewListSize() = next.size
            override fun areItemsTheSame(old: Int, new: Int) = before[old].id == next[new].id
            override fun areContentsTheSame(old: Int, new: Int) = before[old] == next[new]
        })
        rows = next
        change.dispatchUpdatesTo(this)
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val layout = if (adds) R.layout.item_group_pick_add else R.layout.item_group_pick_remove
        return Holder(LayoutInflater.from(parent.context).inflate(layout, parent, false))
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        holder.number.text = row.number
        holder.note.text = row.note
        holder.note.visibility = if (row.note.isEmpty()) View.GONE else View.VISIBLE
        holder.move.contentDescription = holder.move.context.getString(if (adds) R.string.group_pick_add else R.string.group_pick_remove, row.number)
        holder.move.setOnClickListener { onMove(row.id) }
        holder.itemView.setOnClickListener { onOpen(row.id) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val move: TextView = view.findViewById(R.id.btnGroupPick)
        val number: TextView = view.findViewById(R.id.tvGroupPick)
        val note: TextView = view.findViewById(R.id.tvGroupPickNote)
    }
}
