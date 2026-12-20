package com.israel.cowboyfriend.UI

import android.content.Context
import android.view.View
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow

/**
 * "Take back seen today" in the small window of a tile of the grid. an app turns it on with the bool grid_undo_seen (values/screens.xml): the sheep app does, and
 * in the cattle app the window stays as it was
 */
object SeenUndo {

    private fun isOn(context: Context) = context.resources.getBoolean(R.bool.grid_undo_seen)

    /** whether the window opens for [animal]: always for a calf ("with its mother"), and for another animal only with a tap on a tile that was [seenBefore] the tap */
    fun opensFor(context: Context, animal: Cow, seenBefore: Boolean): Boolean = animal is Calf || (seenBefore && isOn(context))

    /** the rows that [animal] has in the window [content]; [onUndo] runs when the undo is tapped */
    fun bind(content: View, animal: Cow, onUndo: () -> Unit) {
        val calfRows = if (animal is Calf) View.VISIBLE else View.GONE
        content.findViewById<View>(R.id.rowWithMom).visibility = calfRows
        content.findViewById<View>(R.id.rowNoMom).visibility = calfRows
        content.findViewById<View>(R.id.rowUndoSeen).apply {
            visibility = if (isOn(context) && animal.canUndoSeenToday()) View.VISIBLE else View.GONE
            setOnClickListener { onUndo() }
        }
    }
}
