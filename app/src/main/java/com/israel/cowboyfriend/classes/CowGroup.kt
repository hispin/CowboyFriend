package com.israel.cowboyfriend.classes

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** what a group is for; [stored] is the word in the column kind of the table cow_groups (supabase/groups.sql) */
enum class GroupKind(val stored: String) {
    HERD("herd"),
    CALVING("calving"),
    CALVES("calves"),
    TREATMENT("treatment");

    companion object {
        //the kind of a saved word; a herd for an empty or unknown one
        fun fromStored(text: String?): GroupKind = entries.firstOrNull { it.stored == text } ?: HERD
    }
}

/**
 * A group of animals that are kept and treated together (an animal is in one group at a time, see [Cow.groupId]). it has a name, a kind, a color, the
 * grazing area it is in ([pastureId]: its animals are there too, see [GroupRules]) and, for a calving group, the year of the season. it is not deleted
 * but archived, so the history keeps its name. kept on the phone as a json list and in the table cow_groups of the server
 */
@Serializable
data class CowGroup(
    val id: String,
    val name: String,
    val kind: String = GroupKind.HERD.stored,
    val color: String = Pasture.DEFAULT_COLOR,
    @SerialName("pasture_id") val pastureId: String? = null,
    val season: Int? = null,
    val archived: Boolean = false,
    //when it moved to its grazing area, when it was archived and when it was made: timestamptz texts, by the clock of the phone
    @SerialName("pasture_since") val pastureSince: String? = null,
    @SerialName("archived_at") val archivedAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null
)
