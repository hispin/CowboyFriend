package com.israel.cowboyfriend.classes

/**
 * How an animal came to the herd: it was born in it, or it was bought ("origin: born in the herd / bought" in the list of fields for
 * Ofer, and "born in the herd (before the app) / bought" for Binyamin). the animals that are in the app already have no origin (it
 * is [Cow.origin] = null, "not known"): an animal that was added to the app as a grown cow was not necessarily born in the herd
 */
enum class Origin(val stored: String) {
    BORN_IN_HERD("born_in_herd"),
    PURCHASED("purchased");

    companion object {
        //the origin of a saved text; null (not known) for an empty or unknown text
        fun fromStored(text: String?): Origin? = entries.firstOrNull { it.stored == text?.trim()?.lowercase() }
    }
}
