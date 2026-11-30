package com.israel.cowboyfriend.classes

/** what a line of the history of the groups says; [stored] is the word in the column kind of the table group_log (supabase/groups.sql) */
enum class GroupLogKind(val stored: String) {
    CREATED("created"),
    PASTURE("pasture"),
    ARCHIVED("archived"),
    RESTORED("restored"),
    ANIMAL("animal");

    companion object {
        //the kind of a saved word, null for a word that this version does not know
        fun fromStored(text: String?): GroupLogKind? = entries.firstOrNull { it.stored == text }
    }
}

/**
 * one line of the history table of the server: what happened ([kind]), when, and to which group. for an animal that moved: [animalId], the group it left
 * ([fromGroup]) and the one it came into ([groupId]); null is "no group". for a group that moved: the two grazing areas. [by] is who did it
 */
data class GroupLogRow(
    val kind: GroupLogKind,
    val at: Long,
    val groupId: String?,
    val fromGroup: String? = null,
    val animalId: Int? = null,
    val fromPasture: String? = null,
    val toPasture: String? = null,
    val by: String? = null
)

/** one line of the history screen: one change; the animals that moved together are one entry ([animals] are their ids) */
data class GroupHistoryEntry(
    val kind: GroupLogKind,
    val at: Long,
    val groupId: String?,
    val fromGroup: String?,
    val animals: List<Int>,
    val fromPasture: String?,
    val toPasture: String?,
    val by: String?
)

/** the history of the groups as the screen shows it, worked out from the lines of the server */
object GroupHistory {

    private const val MINUTE = 60_000L

    /**
     * the entries, the latest first. animals that moved in the same minute from the same group into the same group, by the same user, are one entry.
     * [groupId] keeps only what happened to this group (also animals that left it)
     */
    fun build(rows: List<GroupLogRow>, groupId: String? = null): List<GroupHistoryEntry> {
        val own = if (groupId == null) rows else rows.filter { it.groupId == groupId || it.fromGroup == groupId }
        val (moves, others) = own.partition { it.kind == GroupLogKind.ANIMAL }
        val together = moves.groupBy { listOf(it.at / MINUTE, it.fromGroup, it.groupId, it.by) }.values.map { same ->
            entry(same.maxByOrNull { it.at } ?: same.first(), same.mapNotNull { it.animalId }.distinct())
        }
        return (together + others.map { entry(it, emptyList()) })
            .sortedWith(compareByDescending<GroupHistoryEntry> { it.at / MINUTE }.thenByDescending { rank(it.kind) }.thenByDescending { it.at })
    }

    //the order of the entries of one minute, the later one first: a group is made (or brought back) before animals move, and removed after them
    private fun rank(kind: GroupLogKind): Int = when (kind) {
        GroupLogKind.ARCHIVED -> 3
        GroupLogKind.ANIMAL -> 2
        GroupLogKind.PASTURE -> 1
        GroupLogKind.CREATED, GroupLogKind.RESTORED -> 0
    }

    private fun entry(row: GroupLogRow, animals: List<Int>) =
        GroupHistoryEntry(row.kind, row.at, row.groupId, row.fromGroup, animals, row.fromPasture, row.toPasture, row.by)
}
