package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import com.israel.cowboyfriend.R

/** The breed of an animal in the language of the app: it is saved in Hebrew (breed_stored), and shown by the name in the same place of breed_names */
object Breeds {

    /** the name to show, or null when the breed is not known; a breed that is not in the list is shown as it was saved */
    fun name(context: Context, stored: String?): String? {
        val breed = stored?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val place = context.resources.getStringArray(R.array.breed_stored).indexOf(breed)
        return context.resources.getStringArray(R.array.breed_names).getOrNull(place)?.takeIf { place > 0 } ?: breed
    }
}
