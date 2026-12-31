package com.israel.cowboyfriend.UI

import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.ewe.EweName
import com.israel.cowboyfriend.UI.ewe.EwePicker
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.WeanedFor
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.WEANED_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The window of a weaning: what the young one is for. to raise or to breed it moves on by its sex; for sale or for fattening (wean_has_fattening)
 * it stays a calf or a lamb with that tag. "cancel" changes nothing. the same window changes the purpose of one that was weaned already
 */
object WeanChoice {

    /** the weaning of [calf], today */
    fun wean(activity: FragmentActivity, model: MyViewModelSupbase, calf: Calf) {
        //the sex decides where it moves on to: without one it is not weaned
        if (CowLabels.genderIndex(calf.gender) < 0) {
            Toast.makeText(activity, R.string.weaned_need_gender, Toast.LENGTH_LONG).show()
            return
        }
        show(activity, model, calf, R.string.wean_title, R.string.wean_message) { purpose ->
            calf.weanedAt = System.currentTimeMillis()
            save(activity, model, calf, purpose, R.string.weaned_saved)
        }
    }

    /** another purpose for [calf], that was weaned already */
    fun change(activity: FragmentActivity, model: MyViewModelSupbase, calf: Calf) =
        show(activity, model, calf, R.string.wean_change_title, R.string.wean_change_message) { purpose ->
            save(activity, model, calf, purpose, R.string.wean_changed)
        }

    private fun show(activity: FragmentActivity, model: MyViewModelSupbase, calf: Calf, title: Int, message: Int, choose: (String?) -> Unit) {
        val female = CowLabels.genderIndex(calf.gender) == 1
        val stays = activity.getString(R.string.wean_stays_hint)
        //a replacement heifer: raising her is marked
        val chosen = calf.candidate == true && female
        val rows = listOfNotNull(
            EwePicker.Row(
                activity.getString(if (female) R.string.wean_raise else R.string.wean_breed),
                activity.getString(if (chosen) R.string.replacement_tag else if (female) R.string.wean_raise_hint else R.string.wean_breed_hint),
                marked = chosen
            ) { choose(null) },
            EwePicker.Row(activity.getString(R.string.wean_sale), stays) { choose(WeanedFor.SALE) },
            EwePicker.Row(activity.getString(R.string.wean_fattening), stays) { choose(WeanedFor.FATTENING) }
                .takeIf { activity.resources.getBoolean(R.bool.wean_has_fattening) },
            EwePicker.Row(activity.getString(R.string.voice_cancel)) {}
        )
        EwePicker.show(activity, model, activity.getString(title, EweName.title(activity, calf)), rows, activity.getString(message))
    }

    private fun save(activity: FragmentActivity, model: MyViewModelSupbase, calf: Calf, purpose: String?, savedRes: Int) {
        val context = activity.applicationContext
        calf.weanedFor = purpose
        model.dbUpdateCowDetails(calf, WEANED_TYPE, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) =
                Toast.makeText(context, if (result == 1) savedRes else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
        })
    }
}
