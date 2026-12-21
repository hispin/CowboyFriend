package com.israel.cowboyfriend.UI.ewe

import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The question before a lambing is deleted: only its record, or also its lambs. the card of the lambing closes by itself when it is gone */
class LambingDelete(private val activity: FragmentActivity, private val model: MyViewModelSupbase) {

    fun ask(ewe: Mom, calving: Calving) {
        val lambs = model.cowsDetails.orEmpty().filter { it.id in calving.calfIds }
        val rows = ArrayList<EwePicker.Row>()
        if (lambs.isEmpty()) {
            rows.add(EwePicker.Row(activity.getString(R.string.ewe_item_delete), serious = true) { delete(ewe, calving, emptyList()) })
        } else {
            rows.add(EwePicker.Row(activity.getString(R.string.lambing_delete_only), activity.getString(R.string.lambing_delete_only_hint)) { delete(ewe, calving, emptyList()) })
            //one that was weaned has a history of its own: it is deleted only from its own card
            if (lambs.all { it is Calf }) rows.add(
                EwePicker.Row(
                    activity.resources.getQuantityString(R.plurals.lambing_delete_lambs, lambs.size, lambs.size), activity.getString(R.string.lambing_delete_lambs_hint), serious = true
                ) { delete(ewe, calving, lambs) }
            )
        }
        rows.add(EwePicker.Row(activity.getString(R.string.voice_cancel)) {})
        val message = if (LambingChange.toReopen(ewe, calving).isEmpty()) R.string.lambing_delete_message else R.string.lambing_delete_pregnancy
        EwePicker.show(activity, model, activity.getString(R.string.ewe_delete_title, nameOf(calving)), rows, activity.getString(message))
    }

    private fun nameOf(calving: Calving): String {
        val day = if (calving.calvedAt > 0) SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(calving.calvedAt)) else activity.getString(R.string.ewe_none)
        return activity.getString(if (calving.outcome == CalvingOutcome.ABORTED) R.string.lambing_card_abortion else R.string.lambing_card_title, day)
    }

    private fun delete(ewe: Mom, calving: Calving, lambs: List<Cow>) {
        //the list may have been read again while the question was open
        val now = model.cowsDetails?.firstOrNull { it.id == ewe.id } as? Mom
        val found = now?.calvings?.firstOrNull { it === calving || (it.id == calving.id && it.calvedAt == calving.calvedAt) }
        val ids = lambs.map { it.id }.toSet()
        val done = now != null && found != null && LambingRecords(model).delete(now, found, model.cowsDetails.orEmpty().filter { it.id in ids })
        Toast.makeText(activity, if (done) R.string.ewe_deleted else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
    }
}
