package com.israel.cowboyfriend.UI.animalform

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.Spinner
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.BreedList

/**
 * The list of the breeds, in the screen of the added animal and in the edit window (section_add_breed.xml). an app without a list of breeds (breed_names is empty:
 * the cattle app) has no field. the first name is "unknown" and the last is "other", which opens a field for the name; what is saved is the Hebrew name
 * (breed_stored), whatever the language of the app is
 */
class BreedField private constructor(private val spinner: Spinner, private val typed: EditText, private val list: BreedList, private val first: String?) {

    /** the chosen breed as it is saved, null for "unknown" */
    val chosen: String? get() = list.toSave(spinner.selectedItemPosition, typed.text?.toString())

    /** puts the breed on [cow], only when another one was chosen */
    fun applyTo(cow: Cow) {
        if (chosen != first) cow.breed = chosen
    }

    companion object {
        /** adds the field to the end of [slot], with [current] chosen; null when the app has no breeds */
        fun bind(slot: ViewGroup, current: String? = null): BreedField? {
            val context = slot.context
            val names = context.resources.getStringArray(R.array.breed_names).toList()
            if (names.isEmpty()) return null
            val list = BreedList(names, context.resources.getStringArray(R.array.breed_stored).toList())
            val section = LayoutInflater.from(context).inflate(R.layout.section_add_breed, slot, false)
            slot.addView(section)
            val spinner = section.findViewById<Spinner>(R.id.spAddBreed)
            val typed = section.findViewById<EditText>(R.id.etAddBreedOther)
            val adapter = ArrayAdapter(context, R.layout.item_spinner_mom, names)
            adapter.setDropDownViewResource(R.layout.item_spinner_mom)
            spinner.adapter = adapter
            spinner.setSelection(list.placeOf(current))
            typed.setText(list.typedOf(current))
            spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    typed.visibility = if (position == list.other) View.VISIBLE else View.GONE
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
            return BreedField(spinner, typed, list, current?.trim()?.takeIf { it.isNotEmpty() })
        }
    }
}
