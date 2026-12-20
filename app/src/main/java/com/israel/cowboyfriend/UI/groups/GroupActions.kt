package com.israel.cowboyfriend.UI.groups

import android.content.Context
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.AnimalCardScreen
import com.israel.cowboyfriend.UI.events.CowHistoryDialogFragment
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/** what is done to a whole group from its card: moving it to another grazing area, moving it into another group, and taking the last change back */
object GroupActions {

    private const val HISTORY_TAG = "CowHistoryDialogFragment"

    /** a tap on an animal in a screen of the groups: its own card in an app that has one (see [AnimalCardScreen]), otherwise its history */
    fun openAnimal(screen: DialogFragment, model: MyViewModelSupbase, id: Int) {
        val animal = model.weighings.cowOf(id) ?: return
        if (AnimalCardScreen.open(screen.activity, animal)) return
        val manager = screen.parentFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(HISTORY_TAG) != null) return
        CowHistoryDialogFragment.newInstance(id).show(manager, HISTORY_TAG)
    }

    //the animals of the group that graze apart from it
    private fun apartCount(model: MyViewModelSupbase, group: CowGroup): Int =
        GroupRules.members(model._cowsDetails.value.orEmpty(), group.id).count { GroupRules.isApart(it, group) }

    /** the window of the new grazing area of [group]; the animals that are apart stay unless the box is checked */
    fun movePasture(context: Context, model: MyViewModelSupbase, group: CowGroup) {
        val areas = model.map.knownPastures().filter { !it.archived }
        val ids = listOf<String?>(null) + areas.map { it.id }
        val items = listOf(ChoiceChips.Item(context.getString(R.string.cow_pasture_none))) + areas.map { ChoiceChips.Item(it.name, it.color) }
        val apart = apartCount(model, group)
        //the box has a meaning for an area only (not for "no area")
        val check = GroupCheck(context.getString(R.string.group_apart_check, apart), false) { apart > 0 && it > 0 }
        val question = GroupQuestion(
            context.getString(R.string.group_move_pasture_title, group.name), context.getString(R.string.group_move_yes),
            choices = items, selected = ids.indexOf(group.pastureId), checks = listOf(check)
        )
        GroupDialogs.show(context, question) { chosen, checked ->
            if (chosen < 0) return@show false
            val area = ids[chosen]
            if (area != group.pastureId) {
                val label = if (area == null) context.getString(R.string.group_did_pasture_none, group.name)
                else context.getString(R.string.group_did_pasture, group.name, items[chosen].label)
                model.groups.save(group.copy(pastureId = area), emptyList(), emptyList(), label, bringApart = checked[0])
            }
            true
        }
    }

    /** the window that moves all the animals of [from] into another group; [onMoved] gets the group they moved to */
    fun merge(context: Context, model: MyViewModelSupbase, from: CowGroup, onMoved: (String) -> Unit) {
        val targets = model.groups.known().filter { it.id != from.id }
        val members = GroupRules.members(model._cowsDetails.value.orEmpty(), from.id).size
        val apart = apartCount(model, from)
        val question = GroupQuestion(
            context.getString(R.string.group_merge_title, from.name), context.getString(R.string.group_move_yes),
            message = context.getString(R.string.group_merge_message, members),
            choices = targets.map { ChoiceChips.Item(it.name, it.color) },
            checks = listOf(
                //the animals that are apart can be taken to the area of the new group (when it has one)
                GroupCheck(context.getString(R.string.group_apart_check, apart), false) { apart > 0 && targets.getOrNull(it)?.pastureId != null },
                GroupCheck(context.getString(R.string.group_merge_remove), false)
            )
        )
        GroupDialogs.show(context, question) { chosen, checked ->
            val to = targets.getOrNull(chosen)
            if (to == null) {
                Toast.makeText(context, R.string.group_merge_pick, Toast.LENGTH_SHORT).show()
                return@show false
            }
            model.groups.merge(from, to, checked[0], checked[1], context.getString(R.string.group_did_merge, members, from.name, to.name))
            onMoved(to.id)
            true
        }
    }

    /** asks, and takes the last change of the groups back */
    fun undo(context: Context, model: MyViewModelSupbase) {
        val action = model.groups.undo.value ?: return
        GroupDialogs.confirm(
            context, context.getString(R.string.group_undo_title), action.label, context.getString(R.string.group_undo_yes),
            context.getString(R.string.group_undo_keep)
        ) {
            if (model.groups.undoLast()) Toast.makeText(context, R.string.group_undone, Toast.LENGTH_SHORT).show()
        }
    }
}
