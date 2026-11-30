package com.israel.cowboyfriend.UI.groups

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupHistoryEntry
import com.israel.cowboyfriend.classes.GroupLogKind
import com.israel.cowboyfriend.classes.Pasture
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * turns the entries of the history of the groups into the lines of the screen. [groups] are all the groups that are known (also the removed ones),
 * [areas] the grazing areas, [numberOf] the number of an animal by its id (null: not known) and [me] the e-mail of the user (another user is named)
 */
class GroupHistoryTexts(
    private val context: Context,
    private val groups: List<CowGroup>,
    private val areas: List<Pasture>,
    private val numberOf: (Int) -> String?,
    private val me: String?
) {

    private val time = SimpleDateFormat("dd/MM/yy HH:mm", Locale.US)

    fun line(entry: GroupHistoryEntry): GroupHistoryAdapter.Line {
        //the dot is the one of the group the entry is about: where animals came to, or where they left from
        val group = groups.firstOrNull { it.id == (entry.groupId ?: entry.fromGroup) }
        val numbers = if (entry.animals.isEmpty()) "" else context.getString(
            //by the number (90 before 901), and the same number by its year
            R.string.gh_numbers, entry.animals.map { numberOf(it) ?: UNKNOWN }.sorted()
                .sortedBy { FIRST_NUMBER.find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE }.joinToString(", ")
        )
        val key = listOf(entry.kind, entry.at, entry.groupId, entry.fromGroup, entry.by).joinToString("|")
        //another user of the ranch is named by the part of the e-mail before the "@"
        val by = entry.by?.takeIf { !it.equals(me, ignoreCase = true) }?.substringBefore('@').orEmpty()
        return GroupHistoryAdapter.Line(key, time.format(Date(entry.at)), textOf(entry), group?.color, numbers, by)
    }

    private fun name(groupId: String?): String =
        groups.firstOrNull { it.id == groupId }?.name ?: context.getString(R.string.gh_unknown_group)

    private fun area(id: String?): String = when {
        id == null -> context.getString(R.string.cow_pasture_none)
        else -> areas.firstOrNull { it.id == id }?.name ?: context.getString(R.string.gh_unknown_area)
    }

    private fun textOf(entry: GroupHistoryEntry): String = when (entry.kind) {
        GroupLogKind.CREATED -> context.getString(R.string.gh_created, name(entry.groupId))
        GroupLogKind.ARCHIVED -> context.getString(R.string.gh_removed, name(entry.groupId))
        GroupLogKind.RESTORED -> context.getString(R.string.gh_restored, name(entry.groupId))
        GroupLogKind.PASTURE -> context.getString(R.string.gh_pasture, name(entry.groupId), area(entry.fromPasture), area(entry.toPasture))
        GroupLogKind.ANIMAL -> moveText(entry)
    }

    //"3 animals moved from a to b", "came into b" (they had no group) or "left a" (they have none now)
    private fun moveText(entry: GroupHistoryEntry): String {
        val count = entry.animals.size
        val resources = context.resources
        return when {
            entry.fromGroup == null -> resources.getQuantityString(R.plurals.gh_join, count, count, name(entry.groupId))
            entry.groupId == null -> resources.getQuantityString(R.plurals.gh_leave, count, count, name(entry.fromGroup))
            else -> resources.getQuantityString(R.plurals.gh_move, count, count, name(entry.fromGroup), name(entry.groupId))
        }
    }

    private companion object {
        const val UNKNOWN = "?"
        //the number at the start of the name of an animal
        val FIRST_NUMBER = Regex("[0-9]+")
    }
}
