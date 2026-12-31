package com.israel.cowboyfriend.UI.groups

import android.view.View
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.UI.helper.ChoiceMenu

/** the title of a new group is also the choice of its type: a group with a name, or a built-in one. an app without built-in groups leaves the title as it is */
object GroupTypeLine {

    const val REGULAR = 0
    const val REPLACEMENT = 1

    /** makes the title of the screen the choice, with the type [shown]; [onOther] runs when the other type is chosen (the screen of that type takes the place of this one) */
    fun bind(view: View, shown: Int, onOther: () -> Unit) {
        val title = view.findViewById<TextView>(R.id.tvGroupEditTitle)
        val context = view.context
        val items = listOf(R.string.group_type_regular, R.string.group_replacement).map { ChoiceChips.Item(context.getString(it)) }
        //a regular group is called "new group" on the title, and a built-in one by its name
        ChoiceMenu(title, items, shown, { if (it == REGULAR) context.getString(R.string.group_new_title) else items[it].label }) { chosen ->
            if (chosen != shown) {
                //the title keeps the type of this screen until the screen is really replaced (the user may be asked first)
                bind(view, shown, onOther)
                onOther()
            }
        }
    }
}
