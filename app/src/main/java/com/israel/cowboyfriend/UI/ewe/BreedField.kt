package com.israel.cowboyfriend.UI.ewe

import android.view.View
import android.widget.EditText
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.global.BreedList
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.classes.Cow

/**
 * The breed in a form: a line that opens the list of the breeds, and under it a field for the name of "other". the same in the details of an animal and in the
 * first lambing. [start] is the breed that is saved now, and [saved] the place in the list that a rotation of the phone kept (null when the form is new)
 */
class BreedField(private val line: TextView, private val otherBox: View, private val otherName: EditText, start: String?, saved: Int?) {

    private val breeds = line.resources.let { BreedList(it.getStringArray(R.array.breed_names).toList(), it.getStringArray(R.array.breed_stored).toList()) }

    /** the place in the list of the breeds */
    var place = saved ?: breeds.placeOf(start)
        private set

    init {
        if (saved == null) otherName.setText(breeds.typedOf(start))
        draw()
    }

    /** [pick] opens the list: it gets the names and what to do with the place that was chosen */
    fun onTap(pick: (List<String>, (Int) -> Unit) -> Unit) = line.setOnClickListener {
        pick(breeds.names) {
            place = it
            draw()
        }
    }

    /** what is saved, null for "unknown" */
    fun value(): String? = breeds.toSave(place, otherName.text?.toString())

    private fun draw() {
        line.text = breeds.names[place]
        otherBox.visibility = if (place == breeds.other) View.VISIBLE else View.GONE
    }
}

/** Finds two animals that could not be told apart */
object NumberTwin {
    /** another living animal of [flock] with the same [number] and the same year of birth. only when the number or the birth of [animal] was changed in the form */
    fun of(animal: Cow, number: Int?, born: Long?, flock: List<Cow>): Cow? {
        if (number == null || (number == animal.number && born == animal.created_at)) return null
        val label = CowLabels.momLabel(number, born)
        return flock.firstOrNull { it.id != animal.id && !it.isCorpse && CowLabels.momLabel(it.number, it.created_at) == label }
    }
}
