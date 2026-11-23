package com.israel.cowboyfriend.UI.events

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.ImageView
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The list of the calvings of a mother (a tap on "calvings: 3" of her card): one row for every calf that was born (the newest calving first) and one
 * for every calving that gave no calf (a dead calf, an abortion). a row of a calf that is in the list of the cows opens the details of that calf
 * ([onOpenCalf]); a calving that has no calf in the list is only shown.
 */
class CalvingsListDialog(
    private val activity: FragmentActivity,
    private val mother: Mom,
    private val allCows: List<Cow>,
    private val onOpenCalf: (Cow) -> Unit
) {

    private val dayFormat = SimpleDateFormat("dd/MM/yy", Locale.US)

    fun show() {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_pick_list, null, false)
        content.findViewById<TextView>(R.id.tvPickTitle).text =
            activity.getString(R.string.calvings_list_title, activity.getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(mother)))
        val list = content.findViewById<ViewGroup>(R.id.llPickList)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.92f)
            window?.setDimAmount(0.55f)
        }

        val calvings = mother.calvings.sortedByDescending { it.calvedAt }
        for (calving in calvings) {
            val day = dayFormat.format(Date(calving.calvedAt))
            val hint = hintOf(calving)
            if (calving.calfIds.isEmpty()) {
                //a calving that gave no calf: only shown
                val title = if (calving.outcome == CalvingOutcome.ABORTED) R.string.calving_row_aborted else R.string.calving_row_dead
                addRow(list, if (calving.outcome == CalvingOutcome.ABORTED) R.drawable.ic_chip_warning else R.drawable.ic_chip_skull,
                    activity.getString(title) + " · " + day, hint, null)
                continue
            }
            if (calving.calfIds.size == 1) {
                //one calf: the row opens it at once
                addCalfRow(list, calving.calfIds[0], day, hint, dialog)
            } else {
                //twins (or more): one row for the calving, and a tap on it opens the list of its calves, and from there each calf
                val title = activity.getString(R.string.calving_row_calves, calving.calfIds.size) + " · " + day
                addRow(list, R.drawable.ic_chip_cow, title, hintOf(calving, withLitter = false), {
                    dialog.dismiss()
                    showCalves(calving, day)
                })
            }
        }
        if (calvings.isEmpty()) {
            list.addView(TextView(activity).apply {
                setText(R.string.calvings_list_empty)
                setTextColor(activity.getColor(R.color.ww_ink_soft))
                textSize = 16f
                setPadding(8, 16, 8, 8)
            })
        }
        //the calvings from before the animal came to the herd have no records: only their number is shown
        val before = mother.calvingsBeforeArrival ?: 0
        if (before > 0) {
            list.addView(TextView(activity).apply {
                text = activity.getString(R.string.calvings_list_before, before)
                setTextColor(activity.getColor(R.color.ww_ink_soft))
                textSize = 14f
                setPadding(8, 16, 8, 0)
            })
        }
        content.findViewById<View>(R.id.btnPickCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    //the row of one calf: its number and the day, and a tap opens its view window; a calf that is not in the list any more is only shown
    private fun addCalfRow(list: ViewGroup, calfId: Int, day: String, hint: String, dialog: Dialog) {
        val calf = allCows.firstOrNull { it.id == calfId }
        if (calf == null) {
            addRow(list, R.drawable.ic_chip_cow, activity.getString(R.string.calving_row_calf_missing) + " · " + day, hint, null)
        } else {
            val label = CowLabels.momLabel(calf.number, calf.created_at) ?: calf.number?.toString() ?: "-"
            addRow(list, R.drawable.ic_chip_cow, activity.getString(R.string.calving_row_calf, CowLabels.momLabelForScreen(label)) + " · " + day, hint) {
                dialog.dismiss()
                onOpenCalf(calf)
            }
        }
    }

    //the calves of one calving with more than one calf: a row for each, and "back" goes to the list of the calvings
    private fun showCalves(calving: Calving, day: String) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_pick_list, null, false)
        content.findViewById<TextView>(R.id.tvPickTitle).text = activity.getString(R.string.calving_row_calves, calving.calfIds.size) + " · " + day
        val list = content.findViewById<ViewGroup>(R.id.llPickList)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.92f)
            window?.setDimAmount(0.55f)
        }
        for (calfId in calving.calfIds) addCalfRow(list, calfId, day, "", dialog)
        val back = content.findViewById<TextView>(R.id.btnPickCancel)
        back.setText(R.string.calvings_back)
        back.setOnClickListener {
            dialog.dismiss()
            show()
        }
        dialog.show()
    }

    //the second line of a row: how many were born (twins...) and how the calving went (when it was not the usual)
    private fun hintOf(calving: Calving, withLitter: Boolean = true): String {
        val parts = ArrayList<String>()
        if (withLitter && calving.litterSize > 1) parts.add(activity.getString(R.string.calving_row_litter, calving.litterSize))
        if (calving.difficulty != CalvingDifficulty.NONE) {
            CalvingDifficulty.LABELS.getOrNull(calving.difficulty)?.let { parts.add(activity.getString(it)) }
        }
        return parts.joinToString(" · ")
    }

    private fun addRow(list: ViewGroup, iconRes: Int, title: String, hint: String, onClick: (() -> Unit)?) {
        val row = LayoutInflater.from(activity).inflate(R.layout.item_action_row, list, false)
        row.findViewById<ImageView>(R.id.ivActionIcon).setImageResource(iconRes)
        row.findViewById<TextView>(R.id.tvActionTitle).text = title
        val hintView = row.findViewById<TextView>(R.id.tvActionHint)
        hintView.text = hint
        hintView.visibility = if (hint.isEmpty()) View.GONE else View.VISIBLE
        if (onClick != null) {
            row.setOnClickListener { onClick() }
        } else {
            //a row that opens nothing is quiet: no tap effect
            row.isClickable = false
            row.foreground = null
            row.alpha = 0.8f
        }
        list.addView(row)
    }
}
