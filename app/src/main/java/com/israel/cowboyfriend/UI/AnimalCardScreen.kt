package com.israel.cowboyfriend.UI

import android.os.Bundle
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom

/**
 * A full screen card of a mother, or of a calf and a bull, that an app may have of its own. the app names its screens in mother_card_screen and calf_card_screen (a DialogFragment that gets
 * [ARG_ANIMAL_ID]); the texts are empty in main, so an app that does not name one (the cattle app) opens the edit window as always
 */
object AnimalCardScreen {

    const val ARG_ANIMAL_ID = "animalId"
    private const val TAG = "AnimalCardScreen"

    /** opens the card of [animal]; false when the app has none for this animal, and then nothing was opened */
    fun open(activity: FragmentActivity?, animal: Cow): Boolean {
        val name = when {
            animal is Mom -> R.string.mother_card_screen
            else -> R.string.calf_card_screen
        }
        val screen = activity?.getString(name).orEmpty()
        val id = animal.id
        if (activity == null || screen.isEmpty() || id == null) return false
        val manager = activity.supportFragmentManager
        //a second quick tap does not open a second card
        if (manager.isStateSaved || manager.findFragmentByTag(TAG) != null) return true
        val card = manager.fragmentFactory.instantiate(activity.classLoader, screen) as DialogFragment
        card.arguments = Bundle().apply { putInt(ARG_ANIMAL_ID, id) }
        card.showNow(manager, TAG)
        return true
    }
}
