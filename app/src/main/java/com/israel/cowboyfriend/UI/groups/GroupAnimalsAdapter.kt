package com.israel.cowboyfriend.UI.groups

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R

/**
 * The list of animals of the screens of a group: every row is a number with its type, an optional second line, and in the screen of the choice a mark
 * whether the animal is chosen. [onTap] gets the id of the animal of a tapped row
 */
class GroupAnimalsAdapter(private val selectable: Boolean, private val onTap: (Int) -> Unit) : RecyclerView.Adapter<GroupAnimalsAdapter.Holder>() {

    /** a row: the id of the animal, its two lines (the second may be empty) and whether it is chosen */
    data class Row(val id: Int, val title: CharSequence, val note: CharSequence, val checked: Boolean = false)

    private var rows: List<Row> = emptyList()

    //only the rows that differ are drawn again: on the screen of the choice the list sits under the details of the group, which must not be drawn again
    //while a name or a number is typed
    fun show(next: List<Row>) {
        val before = rows
        val change = DiffUtil.calculateDiff(object : DiffUtil.Callback() {
            override fun getOldListSize() = before.size
            override fun getNewListSize() = next.size
            override fun areItemsTheSame(old: Int, new: Int) = before[old].id == next[new].id
            //(the note may be a styled text, so the texts are compared as strings)
            override fun areContentsTheSame(old: Int, new: Int) =
                before[old].checked == next[new].checked && before[old].title.toString() == next[new].title.toString() &&
                    before[old].note.toString() == next[new].note.toString()
        })
        rows = next
        change.dispatchUpdatesTo(this)
    }

    override fun getItemCount(): Int = rows.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_group_animal, parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val row = rows[position]
        holder.title.text = row.title
        holder.note.text = row.note
        holder.note.visibility = if (row.note.isEmpty()) View.GONE else View.VISIBLE
        holder.check.visibility = if (selectable) View.VISIBLE else View.GONE
        holder.check.isChecked = row.checked
        holder.itemView.setOnClickListener { onTap(row.id) }
    }

    class Holder(view: View) : RecyclerView.ViewHolder(view) {
        val check: CheckBox = view.findViewById(R.id.cbGroupAnimal)
        val title: TextView = view.findViewById(R.id.tvGroupAnimal)
        val note: TextView = view.findViewById(R.id.tvGroupAnimalNote)
    }
}
