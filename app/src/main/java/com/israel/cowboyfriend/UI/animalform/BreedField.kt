package com.israel.cowboyfriend.UI.animalform

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Spinner
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow

/**
 * The list of the breeds, in the screen of the added animal and in the edit window (section_add_breed.xml). an app without a list of breeds (breed_names is empty:
 * the cattle app) has no field. the first name is "unknown"; what is saved is the Hebrew name (breed_stored), whatever the language of the app is
 */
class BreedField private constructor(private val spinner: Spinner, private val stored: List<String>, private val first: String?) {

    /** the chosen breed as it is saved, null for "unknown" */
    val chosen: String? get() = stored.getOrNull(spinner.selectedItemPosition)?.takeIf { it.isNotBlank() }

    /** puts the breed on [cow], only when another one was chosen */
    fun applyTo(cow: Cow) {
        if (chosen != first) cow.breed = chosen
    }

    companion object {
        /** adds the field to the end of [slot], with [current] chosen; null when the app has no breeds */
        fun bind(slot: ViewGroup, current: String? = null): BreedField? {
            val context = slot.context
            val names = context.resources.getStringArray(R.array.breed_names).toMutableList()
            if (names.isEmpty()) return null
            val stored = context.resources.getStringArray(R.array.breed_stored).toMutableList()
            val first = current?.trim()?.takeIf { it.isNotEmpty() }
            //a breed that is not in the list stays a choice, so a save does not erase it
            if (first != null && first !in stored) {
                names.add(first)
                stored.add(first)
            }
            val section = LayoutInflater.from(context).inflate(R.layout.section_add_breed, slot, false)
            slot.addView(section)
            val spinner = section.findViewById<Spinner>(R.id.spAddBreed)
            val adapter = ArrayAdapter(context, R.layout.item_spinner_mom, names)
            adapter.setDropDownViewResource(R.layout.item_spinner_mom)
            spinner.adapter = adapter
            spinner.setSelection(if (first == null) 0 else stored.indexOf(first))
            return BreedField(spinner, stored, first)
        }
    }
}
