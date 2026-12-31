package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.chip.ChipGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthEvents
import com.israel.cowboyfriend.classes.HealthIssues
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.offline.CalvingDetailsSync
import com.israel.cowboyfriend.offline.OfflineHub
import com.israel.cowboyfriend.species.Species
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The screen of a new event that opens from the card of a ewe: the kind, its own fields, the day and a note. it saves the same events as the windows of the
 * rest of the app (CowEventDialogs). an abortion is saved as a lambing without a lamb, like everywhere, and the card shows it in the table of the lambings
 */
class EweEventDialogFragment : EweFormDialogFragment() {

    private enum class Kind(val label: Int) {
        MEDICAL(R.string.event_medical_problem), INJURY(R.string.event_injury), ATTACK(R.string.event_attack),
        ABORTION(R.string.ewe_abortion), SUSPICION(R.string.event_suspected_abortion), PREGNANCY(R.string.event_pregnancy), DEATH(R.string.event_death)
    }

    private var kind = Kind.MEDICAL
    //the code of the problem or of the animal that attacked
    private var code: String? = null
    //the day that the lambing is expected (0 for none), worked out from the day until the user changes it
    private var expected = 0L
    private var expectedByHand = false
    private val dictation = CardDictation(this)
    //the microphones of the two fields of the kind: they are shown with their field
    private val microphones = HashMap<Int, View>()

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_event, container, false)
        savedInstanceState?.let {
            kind = Kind.valueOf(it.getString(STATE_KIND, Kind.MEDICAL.name))
            code = it.getString(STATE_CODE)
            expected = it.getLong(STATE_EXPECTED)
            expectedByHand = it.getBoolean(STATE_BY_HAND)
        }
        val event = editing()
        bindForm(view, R.string.ewe_event_title, savedInstanceState)
        if (savedInstanceState == null) expected = Pregnancy.expectedFrom(day, Species.GESTATION_DAYS)
        if (event == null) bindKinds(view) else bindSaved(view, event, savedInstanceState == null)
        bindExpected(view)
        bindVoice(view)
        showKind(view)
        view.findViewById<View>(R.id.btnEweEventSave).setOnClickListener { save(view, it) }
        return view
    }

    //every text of the form can be said (work in the field)
    private fun bindVoice(view: View) {
        microphones.clear()
        for (id in listOf(R.id.etEweEventFirst, R.id.etEweEventSecond)) dictation.button(field(view, id), short = true)?.let { microphones[id] = it }
        dictation.button(field(view, R.id.etEweEventNote), short = false)
    }

    //a rotation of the phone keeps what was entered (the fields keep their texts by themselves)
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_KIND, kind.name)
        outState.putString(STATE_CODE, code)
        outState.putLong(STATE_EXPECTED, expected)
        outState.putBoolean(STATE_BY_HAND, expectedByHand)
    }

    // ----- an event that is saved already -----

    private fun editing(): Event? = itemId?.let { id -> animal()?.events?.firstOrNull { it.id == id } }

    //its kind cannot be changed (that is another event: this one is deleted); everything else is filled with what is saved
    private fun bindSaved(view: View, event: Event, first: Boolean) {
        kind = kindOf(event)
        bindHeader(view, getString(R.string.ewe_item_edit_title, getString(kind.label)))
        view.findViewById<View>(R.id.llEweEventKinds1).visibility = View.GONE
        view.findViewById<View>(R.id.llEweEventKinds2).visibility = View.GONE
        if (!first) return
        changeDay(event.openedAt)
        val other = HealthIssues.OTHER_CODE
        when (event) {
            is MedicalProblem -> event.healthIssueCode?.let {
                code = it.substringBefore(':')
                if (code == other) field(view, R.id.etEweEventFirst).setText(it.substringAfter(':', ""))
            }
            is Attack -> event.predator?.trim()?.takeIf { it.isNotEmpty() }?.let { saved ->
                code = EventLabels.PREDATORS.firstOrNull { it.first == saved.lowercase() }?.first ?: other
                if (code == other && saved != other) field(view, R.id.etEweEventFirst).setText(saved)
            }
            is Injury -> {
                field(view, R.id.etEweEventFirst).setText(event.bodyPart)
                field(view, R.id.etEweEventSecond).setText(event.cause)
            }
            is Death -> field(view, R.id.etEweEventFirst).setText(event.cause)
            is Pregnancy -> {
                expected = event.expectedCalvingDate ?: 0L
                //it follows the day only when the app worked it out from the day
                expectedByHand = event.matingDate?.let { Pregnancy.expectedFrom(it, Species.GESTATION_DAYS) } != event.expectedCalvingDate
            }
            else -> Unit
        }
        field(view, R.id.etEweEventNote).setText(event.description)
    }

    private fun kindOf(event: Event): Kind = when (event) {
        is Injury -> Kind.INJURY
        is Attack -> Kind.ATTACK
        is Death -> Kind.DEATH
        is Pregnancy -> Kind.PREGNANCY
        is SuspectedAbortion -> Kind.SUSPICION
        else -> Kind.MEDICAL
    }

    private fun saveChanges(view: View, ewe: Cow, event: Event, button: View) {
        button.isEnabled = false
        val at = dayMillis(event.openedAt)
        val first = text(view, R.id.etEweEventFirst)
        when (event) {
            is MedicalProblem -> event.healthIssueCode = HealthIssues.build(listOfNotNull(code), first).firstOrNull()
            is Attack -> event.predator = if (code == HealthIssues.OTHER_CODE) first else code
            is Injury -> {
                event.bodyPart = first
                event.cause = text(view, R.id.etEweEventSecond)
            }
            is Death -> event.cause = first
            is Pregnancy -> {
                if (event.matingDate != null) event.matingDate = at
                event.expectedCalvingDate = expected.takeIf { it > 0L }
            }
            else -> Unit
        }
        event.moveTo(at)
        event.description = text(view, R.id.etEweEventNote)
        done(model().records.saveEvent(ewe, event), button)
    }

    // ----- the kind -----

    //two lines of answers with one chosen in both. a pregnancy only for a ewe that is not pregnant, a suspicion only for one that is, and none of them for a lamb. the death is last
    private fun bindKinds(view: View) {
        val ewe = animal()
        val second = listOfNotNull(
            Kind.ABORTION.takeIf { ewe is Mom }, Kind.SUSPICION.takeIf { ewe != null && PregnancyEvents.canAddSuspectedAbortion(ewe) },
            Kind.PREGNANCY.takeIf { ewe != null && PregnancyEvents.canAddPregnancy(ewe) }, Kind.DEATH
        )
        val lines = listOf(
            view.findViewById<ViewGroup>(R.id.llEweEventKinds1) to listOf(Kind.MEDICAL, Kind.INJURY, Kind.ATTACK),
            view.findViewById<ViewGroup>(R.id.llEweEventKinds2) to second
        )
        for ((line, kinds) in lines) {
            choice(line, kinds.map { getString(it.label) }, kinds.indexOf(kind)) { index ->
                lines.filter { it.first !== line }.forEach { (other, _) -> for (i in 0 until other.childCount) other.getChildAt(i).isSelected = false }
                if (kind != kinds[index]) {
                    kind = kinds[index]
                    code = null
                    field(view, R.id.etEweEventFirst).text = null
                    field(view, R.id.etEweEventSecond).text = null
                    showKind(view)
                }
            }
        }
    }

    private fun field(view: View, id: Int): EditText = view.findViewById(id)

    //the fields of the chosen kind
    private fun showKind(view: View) {
        val other = HealthIssues.OTHER_CODE to getString(R.string.health_other)
        val choices = when (kind) {
            //"pregnant" is a state and not a problem, "weak lamb" is not of a ewe, and the udder and the lambing are not of a lamb
            Kind.MEDICAL -> HealthIssues.CATALOG.filter { it.code != HealthEvents.PREGNANT && it.code !in notOf(animal()) }.map { it.code to getString(it.labelRes) } + other
            Kind.ATTACK -> EventLabels.PREDATORS.map { it.first to getString(it.second) } + other
            else -> emptyList()
        }
        showChoices(view, choices)
        view.findViewById<View>(R.id.llEweEventExpected).visibility = if (kind == Kind.PREGNANCY) View.VISIBLE else View.GONE
        showFields(view)
    }

    private fun showChoices(view: View, choices: List<Pair<String, String>>) {
        val label = view.findViewById<TextView>(R.id.tvEweEventPick)
        val group = view.findViewById<ChipGroup>(R.id.cgEweEventPick)
        val visible = if (choices.isEmpty()) View.GONE else View.VISIBLE
        label.visibility = visible
        group.visibility = visible
        label.setText(if (kind == Kind.ATTACK) R.string.event_predator_label else R.string.event_problem_label)
        group.removeAllViews()
        choices.forEach { (choice, name) ->
            val tile = layoutInflater.inflate(R.layout.item_ewe_pick, group, false) as TextView
            tile.text = name
            tile.isSelected = choice == code
            tile.setOnClickListener {
                code = if (code == choice) null else choice
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = choices[i].first == code
                showFields(view)
            }
            group.addView(tile)
        }
    }

    //one or two lines of text: what "other" is, the part of the body and the cause of an injury, the cause of a death
    private fun showFields(view: View) {
        val other = code == HealthIssues.OTHER_CODE
        val first = when (kind) {
            Kind.MEDICAL -> R.string.health_other_hint.takeIf { other }
            Kind.ATTACK -> R.string.event_predator_other_hint.takeIf { other }
            Kind.INJURY -> R.string.event_injury_part_hint
            Kind.DEATH -> R.string.event_death_cause_hint
            else -> null
        }
        val second = R.string.event_injury_cause_hint.takeIf { kind == Kind.INJURY }
        listOf(R.id.etEweEventFirst to first, R.id.etEweEventSecond to second).forEach { (id, hint) ->
            field(view, id).visibility = if (hint == null) View.GONE else View.VISIBLE
            if (hint != null) field(view, id).setHint(hint)
            microphones[id]?.visibility = field(view, id).visibility
        }
    }

    // ----- the expected lambing -----

    private fun bindExpected(view: View) {
        showExpected(view)
        view.findViewById<View>(R.id.tvEweEventExpected).setOnClickListener {
            hideKeyboard()
            val start = if (expected == 0L) System.currentTimeMillis() else expected
            CowEventDialogs(requireActivity(), model()).pickDate(R.string.event_expected_label, start, allowPast = true, allowFuture = true, allowToday = true) {
                expected = it
                expectedByHand = true
                showExpected(view)
            }
        }
        view.findViewById<View>(R.id.btnEweEventExpectedClear).setOnClickListener {
            expected = 0L
            expectedByHand = true
            showExpected(view)
        }
    }

    private fun showExpected(view: View) {
        view.findViewById<TextView>(R.id.tvEweEventExpected).text =
            if (expected == 0L) getString(R.string.event_expected_none) else SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(expected))
        view.findViewById<View>(R.id.btnEweEventExpectedClear).visibility = if (expected == 0L) View.GONE else View.VISIBLE
    }

    override fun onDayChanged() {
        if (!expectedByHand) expected = Pregnancy.expectedFrom(day, Species.GESTATION_DAYS)
        view?.let { showExpected(it) }
    }

    // ----- the save -----

    private fun save(view: View, button: View) {
        if (kind == Kind.MEDICAL && code == null) {
            Toast.makeText(requireContext(), R.string.event_problem_required, Toast.LENGTH_SHORT).show()
            return
        }
        val ewe = animal()
        if (ewe == null) {
            Toast.makeText(requireContext(), R.string.history_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        hideKeyboard()
        if (itemId != null) {
            //an event that was deleted while the form was open is not made again
            editing()?.let { saveChanges(view, ewe, it, button) } ?: done(false, button)
            return
        }
        val title = EweName.title(requireContext(), ewe)
        when (kind) {
            //what is hard to take back is asked first
            Kind.DEATH -> EwePicker.ask(
                requireActivity(), model(), getString(R.string.event_death_confirm_title), getString(R.string.event_death_confirm_message, title),
                getString(R.string.event_death_confirm_yes), serious = true
            ) { saveEvent(view, ewe, button) }
            Kind.ABORTION -> EwePicker.ask(
                requireActivity(), model(), getString(R.string.calving_aborted_title), getString(R.string.calving_aborted_message, title),
                getString(R.string.calving_aborted_save), serious = true
            ) { saveAbortion(view, button) }
            else -> saveEvent(view, ewe, button)
        }
    }

    private fun text(view: View, id: Int): String? = field(view, id).text.toString().trim().takeIf { it.isNotEmpty() }

    private fun saveEvent(view: View, ewe: Cow, button: View) {
        button.isEnabled = false
        val at = CowEventDialogs(requireActivity(), model()).dayToMillis(day)
        val first = text(view, R.id.etEweEventFirst)
        val event: Event = when (kind) {
            Kind.INJURY -> Injury(null, at, bodyPart = first, cause = text(view, R.id.etEweEventSecond))
            Kind.ATTACK -> Attack(null, at, predator = if (code == HealthIssues.OTHER_CODE) first else code)
            Kind.DEATH -> Death(null, at, cause = first)
            Kind.PREGNANCY -> Pregnancy(null, at, matingDate = at, expectedCalvingDate = expected.takeIf { it > 0L })
            Kind.SUSPICION -> SuspectedAbortion(null, at, pregnancyId = PregnancyEvents.openPregnancy(ewe)?.id)
            else -> MedicalProblem(null, at, healthIssueCode = HealthIssues.build(listOfNotNull(code), first).firstOrNull())
        }
        event.description = text(view, R.id.etEweEventNote)
        if (kind == Kind.INJURY || kind == Kind.ATTACK || kind == Kind.DEATH) EwePlace.of(requireContext(), ewe)?.let {
            event.latitude = it.first
            event.longitude = it.second
        }
        model().dbAddEvent(ewe, event, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) = done(result == 1, button)
        })
    }

    private fun saveAbortion(view: View, button: View) {
        button.isEnabled = false
        val at = CowEventDialogs(requireActivity(), model()).dayToMillis(day)
        var saved = false
        model().dbRecordCalvingWithoutCalf(eweId, CalvingOutcome.ABORTED, CalvingDifficulty.NONE, at) { saved = it != null }
        //the note is a change of its own, sent after the abortion
        val note = text(view, R.id.etEweEventNote)
        val ewe = ewe()
        val calving = ewe?.calvings?.firstOrNull { it.outcome == CalvingOutcome.ABORTED && it.calvedAt == at }
        if (saved && note != null && ewe != null && calving != null) {
            CalvingDetailsSync.save(OfflineHub.db, ewe, calving, calving.litterSize, note)
            model()._cowsDetails.value = model().cowsDetails?.toList()
            OfflineHub.requestSync()
        }
        done(saved, button)
    }

    private fun done(saved: Boolean, button: View) {
        if (!isAdded) return
        Toast.makeText(requireContext(), if (saved) R.string.event_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
        if (saved) {
            //the bar of the tour is read again, as after every event
            model().tours.dbLoadTourState()
            dismiss()
        } else {
            button.isEnabled = true
        }
    }

    private companion object {
        //the problems that do not fit the animal: "weak lamb" is only of a lamb, the udder and the lambing are only of a ewe
        fun notOf(animal: Cow?): Set<String> = when (animal) {
            is Mom -> setOf("weak_calf")
            is Calf -> setOf("swollen_udder", "calving")
            else -> setOf("weak_calf", "swollen_udder", "calving")
        }

        const val STATE_KIND = "kind"
        const val STATE_CODE = "code"
        const val STATE_EXPECTED = "expected"
        const val STATE_BY_HAND = "byHand"
    }
}
