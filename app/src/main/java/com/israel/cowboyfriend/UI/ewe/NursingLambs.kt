package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/** The lambs that a ewe nurses now: the tag "nursing" of her card and of her row in the list, and what a tap on it opens */
object NursingLambs {

    fun of(ewe: Cow, flock: List<Cow>?): List<Cow> = ewe.nursingCalves.mapNotNull { (id, _) -> flock?.firstOrNull { it.id == id } }

    /** "nursing 99901 ’26": the number of one lamb, and only how many when there are more (or it has no number), so the tag stays short */
    fun text(context: Context, lambs: List<Cow>): String = when {
        lambs.isEmpty() -> context.getString(R.string.ewe_state_nursing)
        lambs.size == 1 && lambs[0].number != null -> context.getString(R.string.ewe_nursing_numbers, EweName.of(context, lambs[0]))
        else -> context.resources.getQuantityString(R.plurals.ewe_nursing_lambs, lambs.size, lambs.size)
    }

    /** one lamb: [onPick] gets it at once. more: a short list to choose from */
    fun pick(activity: FragmentActivity, model: MyViewModelSupbase, lambs: List<Cow>, onPick: (Cow) -> Unit) {
        if (lambs.size == 1) onPick(lambs[0])
        else if (lambs.isNotEmpty()) EwePicker.show(
            activity, model, activity.getString(R.string.ewe_nursing_title),
            lambs.map { lamb -> EwePicker.Row(EweName.title(activity, lamb), LambText.sexAndAge(activity, lamb)) { onPick(lamb) } }
        )
    }
}
