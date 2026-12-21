package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.groups.GroupDialogs
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.Weighings
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The screen "new lambing" that opens from the card of a ewe (the second phone of the drawing). the ewe is already known. the number of the lambs (1 to 4)
 * decides how many lines of a lamb are shown: number, sex, weight and "born dead". a line that is hidden keeps what was typed in it. there is one note for the
 * whole lambing. "save and back to the card" closes the screen, and the card below already shows the new lambing
 */
class LambingDialogFragment : EweFormDialogFragment() {

    private var count = 1
    private var difficulty = CalvingDifficulty.NONE
    private var milk: Int? = null
    private val rows = ArrayList<LambRow>()
    private val place = EwePlaceField(this)

    //the line of one lamb
    private class LambRow(val root: View) {
        val title: TextView = root.findViewById(R.id.tvLambTitle)
        val number: EditText = root.findViewById(R.id.etLambNumber)
        val weight: EditText = root.findViewById(R.id.etLambWeight)
        val sexes: ViewGroup = root.findViewById(R.id.llLambSex)
        val dead: CheckBox = root.findViewById(R.id.cbLambDead)
        //a male until another answer is chosen
        var sex: Int? = MALE

        fun entry() = LambEntry(number.text.toString(), sex, weight.text.toString(), dead.isChecked)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_lambing, container, false)
        count = savedInstanceState?.getInt(STATE_COUNT) ?: 1
        difficulty = savedInstanceState?.getInt(STATE_DIFFICULTY) ?: CalvingDifficulty.NONE
        milk = savedInstanceState?.getInt(STATE_MILK)?.takeIf { it > 0 }
        bindForm(view, R.string.lambing_title, savedInstanceState)

        place.bind(view, savedInstanceState)
        view.findViewById<View>(R.id.btnLambingSave).setOnClickListener { save() }

        buildRows(view.findViewById(R.id.llLambs), savedInstanceState)
        choice(view.findViewById(R.id.llLambCount), (1..NewLambing.MAX_LAMBS).map { it.toString() }, count - 1) {
            count = it + 1
            showRows()
        }
        //the three usual answers; the others (a caesarean, a wrong position) are in the edit of the app
        val levels = listOf(CalvingDifficulty.NONE, CalvingDifficulty.EASY_PULL, CalvingDifficulty.HARD_PULL)
        val names = listOf(R.string.ewe_went_easy, R.string.ewe_went_pull, R.string.ewe_went_hard).map { getString(it) }
        choice(view.findViewById(R.id.llLambingWent), names, levels.indexOf(difficulty)) { difficulty = levels[it] }
        bindMilk(view.findViewById(R.id.llLambingMilk), milk) { milk = it }
        return view
    }

    //a rotation of the phone keeps what was entered
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_COUNT, count)
        outState.putInt(STATE_DIFFICULTY, difficulty)
        outState.putInt(STATE_MILK, milk ?: 0)
        place.save(outState)
        rows.forEachIndexed { index, row ->
            val entry = row.entry()
            outState.putBundle(STATE_LAMB + index, Bundle().apply {
                putString("number", entry.number)
                putInt("sex", entry.sex ?: -1)
                putString("weight", entry.weight)
                putBoolean("dead", entry.dead)
            })
        }
    }

    override fun onDestroyView() {
        place.stop()
        super.onDestroyView()
    }

    // ----- the fields -----

    //all the lines are made at once and only some are shown, so a smaller number of lambs never erases what was typed
    private fun buildRows(parent: ViewGroup, saved: Bundle?) {
        rows.clear()
        parent.removeAllViews()
        for (index in 0 until NewLambing.MAX_LAMBS) {
            val row = LambRow(layoutInflater.inflate(R.layout.item_lambing_lamb, parent, false))
            parent.addView(row.root)
            rows.add(row)
            row.title.text = getString(R.string.lambing_lamb, index + 1)
            saved?.getBundle(STATE_LAMB + index)?.let {
                row.number.setText(it.getString("number"))
                row.weight.setText(it.getString("weight"))
                row.sex = it.getInt("sex").takeIf { sex -> sex >= 0 }
                row.dead.isChecked = it.getBoolean("dead")
            }
            //a male is chosen at the start (a decision of the user: a tap less for half of the lambs)
            choice(row.sexes, listOf(getString(R.string.ewe_male), getString(R.string.ewe_female)), row.sex ?: -1) { row.sex = it }
            row.dead.setOnCheckedChangeListener { _, _ -> showDead(row) }
            showDead(row)
            //"next" of the keyboard: the number, the weight, and the number of the next lamb
            row.number.setOnEditorActionListener { _, _, _ -> row.weight.requestFocus() }
            row.weight.setOnEditorActionListener { _, _, _ ->
                val next = rows.getOrNull(index + 1)?.takeIf { index + 1 < count }
                if (next == null) hideKeyboard() else (if (next.dead.isChecked) next.weight else next.number).requestFocus()
                true
            }
        }
        showRows()
    }

    private fun showRows() = rows.forEachIndexed { index, row -> row.root.visibility = if (index < count) View.VISIBLE else View.GONE }

    //a dead lamb gets no number
    private fun showDead(row: LambRow) {
        row.number.isEnabled = !row.dead.isChecked
        row.number.alpha = if (row.dead.isChecked) 0.4f else 1f
    }

    // ----- the save -----

    private fun save() {
        val view = view ?: return
        val lambing = NewLambing(day, difficulty, rows.take(count).map { it.entry() }, view.findViewById<EditText>(R.id.etLambingNote).text.toString(), place.value, milk)
        lambing.problem()?.let { (index, problem) ->
            showProblem(rows[index], index, problem)
            return
        }
        //a lambing close to another lambing of the ewe is most probably a mistake: a warning, and the user can save anyway
        if (!gapChecked) {
            val near = ewe()?.let { LambingGap.nearLambing(it, day, LambingGap.days(requireContext())) }
            if (near != null) {
                askGap(near)
                return
            }
        }
        //one tap saves one lambing
        val button = view.findViewById<View>(R.id.btnLambingSave)
        button.isEnabled = false
        hideKeyboard()
        if (!LambingSaver.save(model(), eweId, lambing, deadLambs(lambing))) {
            button.isEnabled = true
            Toast.makeText(requireContext(), R.string.history_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(requireContext(), R.string.lambing_saved, Toast.LENGTH_SHORT).show()
        dismiss()
    }

    //the warning of a lambing that is too close to another one: "save anyway" saves, "back" leaves the form as it is
    private fun askGap(near: Long) {
        val context = requireContext()
        val date = SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(near))
        val between = LambingGap.daysBetween(near, day).toInt()
        //"0 days" reads badly: a lambing on the same day says so
        val message = if (between == 0) getString(R.string.lambing_gap_same_day, date) else getString(R.string.lambing_gap_message, date, between, LambingGap.days(context))
        GroupDialogs.confirm(context, getString(R.string.lambing_gap_title), message, getString(R.string.lambing_gap_yes), getString(R.string.lambing_gap_no)) {
            gapChecked = true
            save()
        }
    }

    private fun showProblem(row: LambRow, index: Int, problem: NewLambing.Problem) {
        val message = when (problem) {
            NewLambing.Problem.SEX_MISSING -> R.string.lambing_sex_missing
            NewLambing.Problem.WEIGHT_WRONG -> R.string.lambing_weight_wrong
            NewLambing.Problem.NUMBER_TWICE -> R.string.lambing_number_twice
        }
        Toast.makeText(requireContext(), getString(message, index + 1), Toast.LENGTH_LONG).show()
        when (problem) {
            NewLambing.Problem.SEX_MISSING -> hideKeyboard()
            NewLambing.Problem.WEIGHT_WRONG -> row.weight.requestFocus()
            NewLambing.Problem.NUMBER_TWICE -> row.number.requestFocus()
        }
        row.root.requestRectangleOnScreen(android.graphics.Rect(0, 0, row.root.width, row.root.height), false)
    }

    //"M 3.5, F": what is known about the lambs when all of them were born dead (empty when nothing was entered)
    private fun deadLambs(lambing: NewLambing): String = lambing.lambs.mapNotNull { lamb ->
        val sex = lamb.sex?.let { getString(if (it == 0) R.string.ewe_male else R.string.ewe_female) }
        val weight = lamb.weightValue?.let { getString(R.string.lambing_kg, Weighings.kgText(it)) }
        listOfNotNull(sex, weight).joinToString(" ").ifEmpty { null }
    }.joinToString(", ")

    //true after the user chose to save a lambing that is close to another one
    private var gapChecked = false

    companion object {
        //the place of a male in the answers, the same as in CowLabels.genderIndex
        private const val MALE = 0
        private const val STATE_COUNT = "count"
        private const val STATE_DIFFICULTY = "difficulty"
        private const val STATE_MILK = "milk"
        private const val STATE_LAMB = "lamb"
    }
}
