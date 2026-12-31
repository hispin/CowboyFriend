package com.israel.cowboyfriend.UI.groups

import android.app.Dialog
import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.CheckBox
import android.widget.TextView
import androidx.core.graphics.drawable.toDrawable
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.ChoiceChips
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing

/** a box of a question of the groups: its text, whether it starts checked, and for which choice it is shown (the position of the chosen chip) */
class GroupCheck(val text: String, val checked: Boolean, val shownFor: (Int) -> Boolean = { true })

/**
 * a question of the groups: the title, the yes button, and what it may hold: a message, chips to choose from ([selected] -1: none is chosen at first),
 * boxes, and another text for the no button
 */
class GroupQuestion(
    val title: String,
    val yes: String,
    val message: String? = null,
    val choices: List<ChoiceChips.Item> = emptyList(),
    val selected: Int = -1,
    val checks: List<GroupCheck> = emptyList(),
    val no: String? = null
)

/** the question windows of the groups, in the style of the app */
object GroupDialogs {

    /**
     * shows [question]. [onYes] gets the position of the chosen chip (-1: none) and for every box whether it is shown and checked; the window closes when it
     * gives back true
     */
    fun show(context: Context, question: GroupQuestion, onYes: (chosen: Int, checked: List<Boolean>) -> Boolean) {
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_group_confirm, null, false)
        content.findViewById<TextView>(R.id.tvGroupConfirmTitle).text = question.title
        content.findViewById<TextView>(R.id.tvGroupConfirmMessage).apply {
            text = question.message.orEmpty()
            visibility = if (question.message.isNullOrEmpty()) View.GONE else View.VISIBLE
        }
        val list = content.findViewById<ViewGroup>(R.id.llGroupConfirmChecks)
        val boxes = question.checks.map { check ->
            val box = LayoutInflater.from(context).inflate(R.layout.item_group_check, list, false) as CheckBox
            box.text = check.text
            box.isChecked = check.checked
            list.addView(box)
            box
        }
        fun showBoxes(chosen: Int) =
            boxes.forEachIndexed { i, box -> box.visibility = if (question.checks[i].shownFor(chosen)) View.VISIBLE else View.GONE }
        val chipGroup = content.findViewById<ViewGroup>(R.id.cgGroupConfirm)
        chipGroup.visibility = if (question.choices.isEmpty()) View.GONE else View.VISIBLE
        val chips = ChoiceChips(chipGroup, question.choices, question.selected) { showBoxes(it) }
        showBoxes(chips.chosen)
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(content)
        dialog.window?.setBackgroundDrawable(android.graphics.Color.TRANSPARENT.toDrawable())
        DialogSizing.apply(dialog, WIDTH)
        content.findViewById<TextView>(R.id.btnGroupConfirmNo).apply {
            text = question.no ?: context.getString(R.string.voice_cancel)
            setOnClickListener { dialog.dismiss() }
        }
        content.findViewById<TextView>(R.id.btnGroupConfirmYes).apply {
            text = question.yes
            setOnClickListener {
                val checked = boxes.map { it.visibility == View.VISIBLE && it.isChecked }
                if (onYes(chips.chosen, checked)) dialog.dismiss()
            }
        }
        dialog.show()
    }

    /** a question with a yes and a no button only */
    fun confirm(context: Context, title: String, message: String, yes: String, no: String? = null, onYes: () -> Unit) {
        show(context, GroupQuestion(title, yes, message, no = no)) { _, _ ->
            onYes()
            true
        }
    }

    /** a mother changed her group: do her calves move with her */
    fun askCalves(context: Context, calves: List<Cow>, onYes: () -> Unit) {
        val numbers = calves.joinToString(", ") { CowLabels.cowIdLabel(context, it) }
        confirm(
            context, context.getString(R.string.group_calves_title), context.getString(R.string.group_calves_message, numbers),
            context.getString(R.string.group_calves_yes), context.getString(R.string.group_calves_no), onYes
        )
    }

    private const val WIDTH = 0.9f
}
