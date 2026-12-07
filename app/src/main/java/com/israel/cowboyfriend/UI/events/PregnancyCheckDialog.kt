package com.israel.cowboyfriend.UI.events

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The window of a pregnancy check: the day (today by default) and the result. nothing is chosen at the start, so a result is never saved by
 * mistake. the check is saved like every event; what it changes about the pregnancy is decided by PregnancyChecks. [windows] gives the date window
 */
class PregnancyCheckDialog(
    private val activity: FragmentActivity,
    private val viewModel: MyViewModelSupbase,
    private val windows: CowEventDialogs
) {

    fun show(cow: Cow) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_pregnancy_check, null, false)
        val number = activity.getString(R.string.card_cow_number, CowLabels.cowIdLabel(cow))
        content.findViewById<TextView>(R.id.tvCheckTitle).text =
            activity.getString(R.string.title_with_number, activity.getString(R.string.event_pregnancy_check), number)
        val dialog = Dialog(activity).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.92f)
            window?.setDimAmount(0.55f)
        }

        var day = System.currentTimeMillis()
        val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
        val tvDate = content.findViewById<TextView>(R.id.tvCheckDate)
        tvDate.text = dayFormat.format(Date(day))
        tvDate.setOnClickListener {
            windows.pickDate(R.string.check_date_label, day, allowPast = true, allowFuture = false, allowToday = true) {
                day = it
                tvDate.text = dayFormat.format(Date(day))
            }
        }

        //one chip for every result; the line under them says what the chosen one changes
        var result: CheckResult? = null
        val chips = content.findViewById<ViewGroup>(R.id.cgCheckResult)
        val effect = content.findViewById<TextView>(R.id.tvCheckEffect)
        val save = content.findViewById<View>(R.id.btnCheckSave)
        save.alpha = DISABLED_ALPHA
        CheckResult.entries.forEach { choice ->
            val chip = TextView(activity, null, 0, R.style.Ww_HealthChip)
            chip.setText(EventLabels.checkResultName(choice))
            chip.setOnClickListener {
                result = choice
                for (i in 0 until chips.childCount) chips.getChildAt(i).isSelected = chips.getChildAt(i) === chip
                effect.setText(effectOf(choice, PregnancyEvents.isPregnant(cow)))
                save.alpha = 1f
            }
            chips.addView(chip)
        }

        content.findViewById<View>(R.id.btnCheckCancel).setOnClickListener { dialog.dismiss() }
        save.setOnClickListener {
            val chosen = result
            if (chosen == null) {
                Toast.makeText(activity, R.string.check_pick_result, Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            //one tap records one check
            save.isEnabled = false
            viewModel.dbAddEvent(cow, PregnancyCheck(cow.id, day, chosen))
            Toast.makeText(activity, R.string.check_saved, Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }
        dialog.show()
    }

    //the sentence under the results: what saving the chosen one does to the pregnancy of the animal
    private fun effectOf(result: CheckResult, pregnant: Boolean): Int = when (result) {
        CheckResult.PREGNANT -> if (pregnant) R.string.check_effect_confirm else R.string.check_effect_open
        CheckResult.EMPTY -> if (pregnant) R.string.check_effect_end else R.string.check_effect_none
        CheckResult.UNCLEAR -> R.string.check_effect_none
    }

    private companion object {
        const val DISABLED_ALPHA = 0.5f
    }
}
