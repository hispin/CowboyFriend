package com.israel.cowboyfriend.UI

import com.israel.cowboyfriend.classes.Cow

/**
 * the group that the list of the animals is filtered by (the filter [CowFilter.GROUP]); it stays while the app runs, like the other choices of the
 * filter bar. [known] are the ids of the groups in use, so "no group" takes also an animal of a group that does not exist any more
 */
object GroupChoice {

    /** the choice "no group" */
    const val NONE = ""

    /** the built-in choice of the replacement heifers (not a group of the herd, see Replacement) */
    const val REPLACEMENT = "replacement"

    //the chosen group: its id, NONE for the animals without a group, null while no group was chosen
    var id: String? = null

    var known: Set<String> = emptySet()

    fun matches(cow: Cow): Boolean {
        if (cow.isCorpse) return false
        return when (val chosen = id) {
            null -> false
            NONE -> cow.groupId.let { it == null || it !in known }
            REPLACEMENT -> com.israel.cowboyfriend.classes.Replacement.isCandidate(cow)
            else -> cow.groupId == chosen
        }
    }
}
