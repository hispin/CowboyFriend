package com.israel.cowboyfriend.UI.ewe

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * A small window of the card of a ewe, with straight lines like its forms: a title, a text (only for a question) and rows to choose from. it is the menu "more", the lists
 * that it opens, and every question ("close the event?"): the answers are rows too
 */
object EwePicker {

    /** one row; [serious] is for what is hard to take back: it is red */
    class Row(val title: String, val hint: String? = null, val serious: Boolean = false, val marked: Boolean = false, val onPick: () -> Unit)

    fun show(activity: FragmentActivity, model: MyViewModelSupbase, title: String, rows: List<Row>, message: String? = null) {
        val content = activity.layoutInflater.inflate(R.layout.dialog_ewe_picker, null, false)
        val dialog = CowEventDialogs(activity, model).newDialog(content, 0.88f, null)
        content.findViewById<TextView>(R.id.tvEwePickerTitle).text = title
        content.findViewById<TextView>(R.id.tvEwePickerMessage).apply {
            text = message
            visibility = if (message == null) View.GONE else View.VISIBLE
        }
        val list = content.findViewById<ViewGroup>(R.id.llEwePickerRows)
        for (row in rows) {
            val view = activity.layoutInflater.inflate(R.layout.item_ewe_picker, list, false)
            view.findViewById<TextView>(R.id.tvEwePickerRow).apply {
                text = row.title
                if (row.serious) setTextColor(ContextCompat.getColor(activity, R.color.ww_rust_dark))
                //the expected choice
                if (row.marked) {
                    text = "✓ ${row.title}"
                    setTextColor(ContextCompat.getColor(activity, R.color.ewe_add))
                }
            }
            view.findViewById<TextView>(R.id.tvEwePickerHint).apply {
                text = row.hint
                visibility = if (row.hint == null) View.GONE else View.VISIBLE
            }
            view.setOnClickListener {
                dialog.dismiss()
                row.onPick()
            }
            list.addView(view)
        }
        dialog.show()
    }

    /** a question: [yes] does [onYes], "cancel" only closes the window */
    fun ask(activity: FragmentActivity, model: MyViewModelSupbase, title: String, message: String, yes: String, serious: Boolean, onYes: () -> Unit) =
        show(activity, model, title, listOf(Row(yes, serious = serious, onPick = onYes), Row(activity.getString(R.string.voice_cancel)) {}), message)
}
