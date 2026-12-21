package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.interfaces.CowRepositoryCB

/**
 * The screen of a pregnancy check that opens from the card of a ewe: the day, the result, and how many fetuses were seen when she is pregnant (not a must).
 * no result is chosen at the start, so a result is never saved by mistake. the check is saved like in the rest of the app (PregnancyChecks decides what it
 * changes about the pregnancy); the fetuses are written in the description of the check, which the card and the history show next to its name
 */
class EweCheckDialogFragment : EweFormDialogFragment() {

    private var result: CheckResult? = null
    //0 when the number is not known
    private var fetuses = 0

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_check, container, false)
        result = savedInstanceState?.getString(STATE_RESULT)?.let { CheckResult.fromStored(it) }
        fetuses = savedInstanceState?.getInt(STATE_FETUSES) ?: 0
        bindForm(view, R.string.event_pregnancy_check, savedInstanceState)
        //a check that is saved already
        editing()?.let { check ->
            bindHeader(view, getString(R.string.ewe_item_edit_title, getString(R.string.event_pregnancy_check)))
            if (savedInstanceState == null) {
                changeDay(check.openedAt)
                result = check.result
                fetuses = (1..NewLambing.MAX_LAMBS).firstOrNull { fetusesText(it) == check.description } ?: 0
            }
        }

        val results = CheckResult.entries
        choice(view.findViewById(R.id.llCheckResult), results.map { getString(EventLabels.checkResultName(it)) }, results.indexOf(result)) {
            result = results[it]
            showResult(view)
        }
        choice(view.findViewById(R.id.llCheckFetuses), (1..NewLambing.MAX_LAMBS).map { it.toString() }, fetuses - 1, canClear = true) { fetuses = it + 1 }
        showResult(view)
        view.findViewById<View>(R.id.btnCheckSave).setOnClickListener { save(it) }
        return view
    }

    private fun editing(): PregnancyCheck? = itemId?.let { id -> animal()?.events?.firstOrNull { it.id == id } as? PregnancyCheck }

    private fun fetusesText(count: Int): String = resources.getQuantityString(R.plurals.ewe_fetuses, count, count)

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_RESULT, result?.stored)
        outState.putInt(STATE_FETUSES, fetuses)
    }

    //the fetuses are only of a pregnant ewe, and a line says what the result changes
    private fun showResult(view: View) {
        view.findViewById<View>(R.id.llCheckFetusesBlock).visibility = if (result == CheckResult.PREGNANT) View.VISIBLE else View.GONE
        val pregnant = ewe()?.let { PregnancyEvents.isPregnant(it) } == true
        val effect = when (result) {
            null -> null
            CheckResult.PREGNANT -> if (pregnant) R.string.check_effect_confirm else R.string.check_effect_open
            CheckResult.EMPTY -> if (pregnant) R.string.check_effect_end else R.string.check_effect_none
            CheckResult.UNCLEAR -> R.string.check_effect_none
        }
        //of a saved check the pregnancy already holds the old result, so the line would say the wrong thing
        view.findViewById<TextView>(R.id.tvCheckEffect).text = effect?.takeIf { itemId == null }?.let { getString(it) }.orEmpty()
    }

    private fun save(button: View) {
        val chosen = result
        if (chosen == null) {
            Toast.makeText(requireContext(), R.string.check_pick_result, Toast.LENGTH_SHORT).show()
            return
        }
        val ewe = ewe()
        if (ewe == null) {
            Toast.makeText(requireContext(), R.string.history_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        //one tap saves one check
        button.isEnabled = false
        if (itemId != null) {
            val done = editing()?.let { model().records.saveCheck(ewe, it, fixed(it, chosen)) } == true
            Toast.makeText(requireContext(), if (done) R.string.check_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
            if (done) dismiss() else button.isEnabled = true
            return
        }
        val check = PregnancyCheck(ewe.id, day, chosen)
        if (chosen == CheckResult.PREGNANT && fetuses > 0) check.description = fetusesText(fetuses)
        model().dbAddEvent(ewe, check, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                if (!isAdded) return
                Toast.makeText(requireContext(), if (result == 1) R.string.check_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
                if (result == 1) dismiss() else button.isEnabled = true
            }
        })
    }

    //the check as it is in the form. a text that is not a number of fetuses (it was written elsewhere) stays
    private fun fixed(saved: PregnancyCheck, chosen: CheckResult) = PregnancyCheck(saved.animalId, dayMillis(saved.openedAt), chosen).apply {
        val written = saved.description?.takeIf { text -> (1..NewLambing.MAX_LAMBS).none { fetusesText(it) == text } }
        description = if (chosen == CheckResult.PREGNANT && fetuses > 0) fetusesText(fetuses) else written
    }

    private companion object {
        const val STATE_RESULT = "result"
        const val STATE_FETUSES = "fetuses"
    }
}
