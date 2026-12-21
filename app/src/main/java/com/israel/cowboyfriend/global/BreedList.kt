package com.israel.cowboyfriend.global

/**
 * The breeds that the app offers: [names] is what is shown and [stored] what is saved, in the same order. the first is "unknown" (nothing is saved) and the last is
 * "other", whose name is typed. a breed that is not in the list is an "other" with its name, so a save does not erase it
 */
class BreedList(val names: List<String>, private val stored: List<String>) {

    val other: Int get() = stored.lastIndex

    /** the place in the list of a breed that is saved */
    fun placeOf(breed: String?): Int {
        val name = clean(breed) ?: return 0
        return stored.indexOf(name).takeIf { it >= 0 } ?: other
    }

    /** the name that was typed for a saved breed, empty when it is one of the list */
    fun typedOf(breed: String?): String = clean(breed)?.takeIf { it !in stored }.orEmpty()

    /** what is saved for a choice, null for "unknown". a typed name that is in the list is that breed, and "other" without a name is saved as "other" */
    fun toSave(place: Int, typed: String?): String? {
        if (place != other) return clean(stored.getOrNull(place))
        val name = clean(typed) ?: return stored[other]
        val known = names.indexOfFirst { it.equals(name, ignoreCase = true) }
        return if (known > 0) stored[known] else name
    }

    private fun clean(text: String?): String? = text?.trim()?.takeIf { it.isNotEmpty() }
}
