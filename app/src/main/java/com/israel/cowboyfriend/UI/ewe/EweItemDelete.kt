package com.israel.cowboyfriend.UI.ewe

import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.WeighingRows
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/** The question before an event, a treatment or a weighing is deleted, and the delete itself. the screen of the item closes by itself when its item is gone */
class EweItemDelete(private val activity: FragmentActivity, private val model: MyViewModelSupbase) {

    fun event(animal: Cow, event: Event) {
        //what else changes with it is said before
        val message = when (event) {
            is PregnancyCheck -> activity.getString(R.string.ewe_delete_check_message)
            is Death -> activity.getString(R.string.ewe_delete_death_message)
            else -> activity.getString(R.string.ewe_delete_message, nameOf(animal))
        }
        ask(EventLabels.title(activity, event), message) { model.records.deleteEvent(animal, event) }
    }

    fun weighing(animal: Cow, weighing: Weighing) = ask(
        activity.getString(R.string.ewe_weighing, Weighings.kgText(weighing.weightKg)) + " · " + WeighingRows.day(weighing.weighedAt),
        activity.getString(R.string.ewe_delete_message, nameOf(animal))
    ) { animal.id?.let { model.weighings.delete(it, weighing) } == true }

    /** a treatment that many ewes got can be taken off this one only, or off all of them */
    fun treatment(animal: Cow, treatment: Treatment) {
        val title = EventLabels.treatmentTitle(activity, treatment)
        val ewes = treatment.animalIds.size
        if (ewes < 2) {
            ask(title, activity.getString(R.string.ewe_delete_message, nameOf(animal))) { model.records.deleteTreatment(treatment) }
            return
        }
        EwePicker.show(
            activity, model, activity.getString(R.string.ewe_delete_title, title),
            listOf(
                EwePicker.Row(activity.getString(R.string.ewe_delete_one, nameOf(animal))) { finish(model.records.removeFromTreatment(animal, treatment)) },
                EwePicker.Row(activity.getString(R.string.ewe_delete_all, ewes), serious = true) { finish(model.records.deleteTreatment(treatment)) },
                EwePicker.Row(activity.getString(R.string.voice_cancel)) {}
            ),
            activity.getString(R.string.ewe_item_given_many, ewes)
        )
    }

    private fun nameOf(animal: Cow) = EweName.title(activity, animal)

    private fun ask(title: String, message: String, delete: () -> Boolean) = EwePicker.ask(
        activity, model, activity.getString(R.string.ewe_delete_title, title), message, activity.getString(R.string.ewe_item_delete), serious = true
    ) { finish(delete()) }

    private fun finish(done: Boolean) {
        Toast.makeText(activity, if (done) R.string.ewe_deleted else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
        if (done) model.tours.dbLoadTourState()
    }
}
