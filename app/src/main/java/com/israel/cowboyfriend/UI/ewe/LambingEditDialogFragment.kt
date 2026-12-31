package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome

/** Fixes a lambing that is saved: its day, how many were born, the place, how it went and the note. the lambs are fixed in their own cards */
class LambingEditDialogFragment : EweFormDialogFragment() {

    private var count = 1
    private var difficulty = CalvingDifficulty.NONE
    private var milk: Int? = null
    //false while a lambing without a known day has none
    private var dayKnown = true
    private val place = EwePlaceField(this)
    private val dictation = CardDictation(this)

    private fun saved(): Calving? = LambingKey.find(requireArguments(), ewe())

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_lambing_edit, container, false)
        val calving = saved()
        bindForm(view, if (calving?.outcome == CalvingOutcome.ABORTED) R.string.lambing_edit_abortion else R.string.lambing_edit_title, savedInstanceState)
        view.findViewById<View>(R.id.btnLambingSave).setOnClickListener { save(view, it) }
        if (calving == null) return view

        count = savedInstanceState?.getInt(STATE_COUNT) ?: maxOf(calving.litterSize, calving.calfIds.size, 1)
        difficulty = savedInstanceState?.getInt(STATE_DIFFICULTY) ?: calving.difficulty
        milk = if (savedInstanceState != null) savedInstanceState.getInt(STATE_MILK).takeIf { it > 0 } else calving.milkScore
        dayKnown = savedInstanceState?.getBoolean(STATE_DAY_KNOWN) ?: (calving.calvedAt > 0)
        if (savedInstanceState == null) {
            if (dayKnown) changeDay(calving.calvedAt)
            view.findViewById<EditText>(R.id.etLambingNote).setText(calving.notes)
        }
        if (!dayKnown) view.findViewById<TextView>(R.id.tvEweFormDate).setText(R.string.details_born_unknown)
        val latitude = calving.latitude
        val longitude = calving.longitude
        place.bind(view, savedInstanceState, if (latitude != null && longitude != null) latitude to longitude else null)
        bindAnswers(view, calving)
        bindVoice(view)
        return view
    }

    private fun bindAnswers(view: View, calving: Calving) {
        //an abortion has no lambs and no "how it went"
        val shown = if (calving.outcome == CalvingOutcome.ABORTED) View.GONE else View.VISIBLE
        for (id in listOf(R.id.llLambCountBox, R.id.tvLambingWentLabel, R.id.llLambingWent, R.id.tvLambingMilkLabel, R.id.llLambingMilk)) view.findViewById<View>(id).visibility = shown
        //one calf at a time (cattle): how many were born follows the calves of the calving, it is not chosen here
        val single = resources.getBoolean(R.bool.card_calving_single)
        if (single) view.findViewById<View>(R.id.llLambCountBox).visibility = View.GONE
        //not less than the lambs that are in the flock
        val counts = (calving.calfIds.size.coerceAtLeast(1)..maxOf(NewLambing.MAX_LAMBS, count)).toList()
        choice(view.findViewById(R.id.llLambCount), counts.map { it.toString() }, counts.indexOf(count)) { count = counts[it] }
        //a cow: every level that the screen of the calf offers. a ewe: the three usual answers, and the one that it has
        val usual = listOf(CalvingDifficulty.NONE, CalvingDifficulty.EASY_PULL, CalvingDifficulty.HARD_PULL)
        val levels = if (single) CalvingDifficulty.LABELS.indices.toList() else (usual + calving.difficulty).distinct()
        choice(view.findViewById(R.id.llLambingWent), levels.map { LambText.howItWent(requireContext(), it) }, levels.indexOf(difficulty)) { difficulty = levels[it] }
        bindMilk(view.findViewById(R.id.llLambingMilk), milk) { milk = it }
    }

    //the note can be said instead of typed
    private fun bindVoice(view: View) {
        if (!resources.getBoolean(R.bool.card_has_voice)) return
        val button = view.findViewById<View>(R.id.btnLambingNoteDictate)
        button.visibility = View.VISIBLE
        button.setOnClickListener {
            hideKeyboard()
            dictation.into(view.findViewById(R.id.etLambingNote))
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_COUNT, count)
        outState.putInt(STATE_DIFFICULTY, difficulty)
        outState.putInt(STATE_MILK, milk ?: 0)
        outState.putBoolean(STATE_DAY_KNOWN, dayKnown)
        place.save(outState)
    }

    override fun onDayChanged() {
        dayKnown = true
    }

    override fun onDestroyView() {
        place.stop()
        super.onDestroyView()
    }

    private fun save(view: View, button: View) {
        val ewe = ewe()
        val old = saved()
        if (ewe == null || old == null) return say(R.string.history_save_failed)
        val at = if (dayKnown) dayMillis(old.calvedAt.takeIf { it > 0 }) else old.calvedAt
        if (at != old.calvedAt && LambingChange.isTaken(ewe, old, at)) return say(R.string.lambing_same_day)
        val found = place.value
        val fixed = old.copy(
            calvedAt = at, litterSize = if (old.outcome == CalvingOutcome.ABORTED) old.litterSize else count, difficulty = difficulty, milkScore = milk,
            notes = view.findViewById<EditText>(R.id.etLambingNote).text.toString().trim().ifEmpty { null }, latitude = found?.first, longitude = found?.second
        )
        button.isEnabled = false
        hideKeyboard()
        //a lambing without an id is found by its day, which may change now
        (parentFragment as? LambingCardDialogFragment)?.follow(fixed)
        val done = LambingRecords(model()).save(ewe, old, fixed)
        say(if (done) R.string.lambing_saved else R.string.history_save_failed)
        if (done) dismiss() else button.isEnabled = true
    }

    private fun say(text: Int) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

    companion object {
        private const val STATE_COUNT = "count"
        private const val STATE_DIFFICULTY = "difficulty"
        private const val STATE_MILK = "milk"
        private const val STATE_DAY_KNOWN = "dayKnown"

        fun of(calving: Calving) = LambingEditDialogFragment().apply { arguments = Bundle().also { LambingKey.put(it, calving) } }
    }
}
