package com.israel.cowboyfriend.UI.events

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.DialogSizing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * what the two windows of the weighings share (the window that adds one and the screen of the history): the row of a weighing, the question before a
 * delete, and how a day, a kind and a gain are written
 */
object WeighingRows {

    fun day(millis: Long): String = SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(millis))

    fun labelOf(kind: WeighingKind): Int = when (kind) {
        WeighingKind.BIRTH -> R.string.weighing_kind_birth
        WeighingKind.WEANING -> R.string.weighing_kind_weaning
        WeighingKind.REGULAR -> R.string.weighing_kind_regular
    }

    //a gain with its sign ("+1.15"); the mark keeps the sign on the left of the number also in Hebrew
    fun signed(gain: Double): String = "‎" + (if (gain > 0) "+" else "") + Weighings.kgText(gain)

    fun signedDaily(gain: Double): String = "‎" + String.format(Locale.US, "%+.2f", gain)

    /**
     * the rows of the first [limit] weighings of [all] (the latest first), put into [list]: the day and the weight, under them why it was weighed and
     * the average gain a day since the weighing before it (taken from [all], so the last row that is shown has it too), and a delete button
     */
    fun fill(list: ViewGroup, all: List<Weighing>, limit: Int, onDelete: (Weighing) -> Unit) {
        val context = list.context
        list.removeAllViews()
        all.take(limit).forEachIndexed { index, weighing ->
            val row = LayoutInflater.from(context).inflate(R.layout.item_weighing_row, list, false)
            row.findViewById<TextView>(R.id.tvWeighingRowTitle).text =
                context.getString(R.string.weighing_row_title, day(weighing.weighedAt), Weighings.kgText(weighing.weightKg))
            row.findViewById<TextView>(R.id.tvWeighingRowDetail).text = detailOf(context, weighing, all.drop(index + 1))
            row.findViewById<View>(R.id.ivWeighingDelete).setOnClickListener { onDelete(weighing) }
            list.addView(row)
        }
    }

    //no gain for the first weighing. a weighing of the same day as the one before it (a second weighing in one day) is compared with the
    //latest weighing of an earlier day, so it has a gain too ([olderOnes]: the weighings before it, the latest first)
    private fun detailOf(context: Context, weighing: Weighing, olderOnes: List<Weighing>): String {
        val label = context.getString(labelOf(weighing.kind))
        val gain = olderOnes.firstNotNullOfOrNull { Weighings.dailyGain(it, weighing) } ?: return label
        return label + " · " + context.getString(R.string.weighing_daily_gain, signedDaily(gain))
    }

    /** asks before [weighing] is deleted; [onYes] runs when the user says yes */
    fun confirmDelete(context: Context, weighing: Weighing, onYes: () -> Unit) {
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.weighing_delete_title)
        content.findViewById<TextView>(R.id.tvConfirmMessage).text =
            context.getString(R.string.weighing_delete_message, Weighings.kgText(weighing.weightKg), day(weighing.weighedAt))
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.weighing_delete)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val question = smallWindow(context, content, QUESTION_WIDTH)
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { question.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            question.dismiss()
            onYes()
        }
        question.show()
    }

    /** a window over a window of the weighings (the question of a delete, the date), in the style of the app */
    fun smallWindow(context: Context, content: View, widthFraction: Float): Dialog = Dialog(context).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(content)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        DialogSizing.apply(this, widthFraction)
        window?.setDimAmount(DIM)
    }

    const val DIM = 0.55f
    private const val QUESTION_WIDTH = 0.9f
}
