package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.global.SHARED_PREF_FILE_NAME
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The screen of a treatment or a vaccine that opens from the card of a ewe. it has the look of the card (straight lines of answers, pairs of fields in one line), so
 * it fits one screen without scrolling. it saves the same treatment as the form of the rest of the app (TreatmentForm), which the list still opens; only the product is a must
 */
class EweTreatmentDialogFragment : EweFormDialogFragment() {

    private var type = TreatmentType.VACCINE
    //the product that the app filled (a text that the user wrote is not replaced when the kind changes)
    private var autoFilled = ""
    private var nextDose = 0L
    //the place in [PLACES], -1 when it was not chosen
    private var place = -1
    private val chosenEvents = LinkedHashSet<String>()
    private val dictation = CardDictation(this)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_treatment, container, false)
        //opened from a problem: it is chosen already, and a problem gets a medicine
        arguments?.getString(ARG_EVENT)?.takeIf { savedInstanceState == null }?.let {
            chosenEvents.add(it)
            type = TreatmentType.MEDICINE
        }
        savedInstanceState?.let {
            type = TreatmentType.fromStored(it.getString(STATE_TYPE))
            nextDose = it.getLong(STATE_NEXT)
            place = it.getInt(STATE_PLACE)
            chosenEvents.addAll(it.getStringArrayList(STATE_EVENTS).orEmpty())
        }
        bindForm(view, R.string.action_treatment, savedInstanceState)
        val saved = editing()
        if (saved != null) bindSaved(view, saved, savedInstanceState == null)
        bindType(view)
        if (saved != null) view.findViewById<EditText>(R.id.etEweTreatmentProduct).setText(saved.productName)
        choice(view.findViewById(R.id.llEweTreatmentPlace), PLACES.map { getString(it) }, place, canClear = true) { place = it }
        bindNextDose(view)
        bindProblems(view.findViewById(R.id.llEweTreatmentProblems))
        view.findViewById<View>(R.id.btnEweTreatmentSave).setOnClickListener { save(view, it) }
        bindVoice(view)
        return view
    }

    //every text of the form can be said (work in the field)
    private fun bindVoice(view: View) {
        dictation.button(view.findViewById(R.id.etEweTreatmentProduct), short = true, prompt = getString(R.string.ewe_treatment_product))
        dictation.button(view.findViewById(R.id.etEweTreatmentDose), short = true, prompt = getString(R.string.ewe_treatment_dose))
        dictation.button(view.findViewById(R.id.etEweTreatmentNote), short = false)
    }

    //a rotation of the phone keeps what was entered (the fields keep their texts by themselves)
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_TYPE, type.stored)
        outState.putLong(STATE_NEXT, nextDose)
        outState.putInt(STATE_PLACE, place)
        outState.putStringArrayList(STATE_EVENTS, ArrayList(chosenEvents))
    }

    // ----- a treatment that is saved already -----

    private fun editing(): Treatment? = itemId?.let { id -> animal()?.treatments?.firstOrNull { it.id == id } }

    private fun bindSaved(view: View, treatment: Treatment, first: Boolean) {
        bindHeader(view, getString(R.string.ewe_item_edit_title, getString(R.string.action_treatment)))
        //one treatment of many ewes is one record: the user knows that all of them change
        val ewes = treatment.animalIds.size
        view.findViewById<TextView>(R.id.tvEweTreatmentMany).apply {
            visibility = if (ewes > 1) View.VISIBLE else View.GONE
            text = getString(R.string.ewe_treatment_many, ewes)
        }
        if (!first) return
        changeDay(treatment.date)
        type = treatment.type
        nextDose = treatment.nextDoseDate ?: 0L
        place = PLACES.indexOfFirst { getString(it) == treatment.location }
        chosenEvents.addAll(treatment.eventIds)
        view.findViewById<EditText>(R.id.etEweTreatmentDose).setText(treatment.dose)
        view.findViewById<EditText>(R.id.etEweTreatmentNote).setText(treatment.notes)
    }

    //only the fields of the form change; the others (the batch, the cost, the other ewes) stay as they are
    private fun changed(treatment: Treatment, form: Treatment): Treatment {
        val mine = animal()?.events.orEmpty().mapNotNull { it.id }.toSet()
        val known = PLACES.map { getString(it) }
        return treatment.copy(
            type = form.type, date = dayMillis(treatment.date), productName = form.productName, dose = form.dose, nextDoseDate = form.nextDoseDate, notes = form.notes,
            //a place that was written elsewhere stays; one that was cleared is sent as an empty text (a missing one is not sent at all)
            location = form.location ?: treatment.location?.let { if (it in known) "" else it },
            eventIds = treatment.eventIds.filter { it !in mine } + form.eventIds,
            healthIssueCode = if (treatment.eventIds.filter { it in mine }.toSet() == form.eventIds.toSet()) treatment.healthIssueCode else form.healthIssueCode
        )
    }

    // ----- the fields -----

    //the kind, and the product that was used the last time for it
    private fun bindType(view: View) {
        val product = view.findViewById<EditText>(R.id.etEweTreatmentProduct)
        autoFilled = lastProduct()
        product.setText(autoFilled)
        val kinds = TreatmentType.entries
        choice(view.findViewById(R.id.llEweTreatmentType), kinds.map { EventLabels.treatmentType(requireContext(), it) }, kinds.indexOf(type)) {
            type = kinds[it]
            if (product.text.toString().trim() == autoFilled) {
                autoFilled = lastProduct()
                product.setText(autoFilled)
            }
        }
    }

    //the same memory as the form of the rest of the app
    private fun preferences() = requireContext().getSharedPreferences(SHARED_PREF_FILE_NAME, Context.MODE_PRIVATE)

    private fun lastProduct(): String = preferences().getString(LAST_PRODUCT_PREFIX + type.stored, "").orEmpty()

    //the next dose: a day in the future (not a must), the X clears it
    private fun bindNextDose(view: View) {
        val line = view.findViewById<TextView>(R.id.tvEweTreatmentNext)
        val clear = view.findViewById<View>(R.id.btnEweTreatmentNextClear)
        fun show() {
            line.text = if (nextDose == 0L) getString(R.string.treatment_next_dose_none) else SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(nextDose))
            clear.visibility = if (nextDose == 0L) View.GONE else View.VISIBLE
        }
        show()
        line.setOnClickListener {
            hideKeyboard()
            val start = if (nextDose == 0L) System.currentTimeMillis() else nextDose
            CowEventDialogs(requireActivity(), model()).pickDate(R.string.treatment_next_dose, start, allowPast = false, allowFuture = true, allowToday = false) {
                nextDose = it
                show()
            }
        }
        clear.setOnClickListener {
            nextDose = 0L
            show()
        }
    }

    //the open problems of the ewe: the treatment can be for one or more of them. without any, nothing is shown
    private fun bindProblems(list: ViewGroup) {
        val problems = openProblems()
        list.visibility = if (problems.isEmpty()) View.GONE else View.VISIBLE
        for (problem in problems) {
            val id = problem.id ?: continue
            val line = layoutInflater.inflate(R.layout.item_ewe_treatment_problem, list, false) as CheckBox
            line.text = getString(R.string.ewe_treatment_problem, EventLabels.title(requireContext(), problem), SimpleDateFormat("dd/MM", Locale.US).format(Date(problem.openedAt)))
            line.isChecked = id in chosenEvents
            line.setOnCheckedChangeListener { _, checked -> if (checked) chosenEvents.add(id) else chosenEvents.remove(id) }
            list.addView(line)
        }
    }

    //and the ones that the treatment that is edited was given for, also when they are closed
    private fun openProblems(): List<Event> {
        val linked = editing()?.eventIds.orEmpty()
        return animal()?.events.orEmpty().filter { it.isProblem() && it.id != null && (it.isOpen() || it.id in linked) }
    }

    // ----- the save -----

    private fun save(view: View, button: View) {
        fun text(id: Int): String? = view.findViewById<EditText>(id).text.toString().trim().takeIf { it.isNotEmpty() }
        val product = text(R.id.etEweTreatmentProduct)
        if (product == null) {
            Toast.makeText(requireContext(), R.string.treatment_product_required, Toast.LENGTH_SHORT).show()
            view.findViewById<View>(R.id.etEweTreatmentProduct).requestFocus()
            return
        }
        val ewe = animal()
        if (ewe == null) {
            Toast.makeText(requireContext(), R.string.history_save_failed, Toast.LENGTH_LONG).show()
            return
        }
        //a problem that was closed while the screen was open is not linked
        val events = openProblems().filter { it.id in chosenEvents }
        val treatment = Treatment(
            type = type,
            date = CowEventDialogs(requireActivity(), model()).dayToMillis(day),
            productName = product,
            dose = text(R.id.etEweTreatmentDose),
            eventIds = events.mapNotNull { it.id },
            healthIssueCode = events.filterIsInstance<MedicalProblem>().firstNotNullOfOrNull { it.healthIssueCode },
            nextDoseDate = nextDose.takeIf { it > 0L },
            notes = text(R.id.etEweTreatmentNote),
            location = PLACES.getOrNull(place)?.let { getString(it) }
        )
        //one tap saves one treatment
        button.isEnabled = false
        hideKeyboard()
        if (itemId != null) {
            val done = editing()?.let { model().records.saveTreatment(changed(it, treatment)) } == true
            Toast.makeText(requireContext(), if (done) R.string.treatment_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
            if (done) dismiss() else button.isEnabled = true
            return
        }
        preferences().edit().putString(LAST_PRODUCT_PREFIX + type.stored, product).apply()
        model().dbAddTreatment(ewe, treatment, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                if (!isAdded) return
                Toast.makeText(requireContext(), if (result == 1) R.string.treatment_saved else R.string.history_save_failed, Toast.LENGTH_SHORT).show()
                if (result == 1) {
                    //the bar of the tour is read again, as after every treatment
                    model().tours.dbLoadTourState()
                    dismiss()
                } else {
                    button.isEnabled = true
                }
            }
        })
    }

    companion object {
        private const val ARG_EVENT = "event"

        /** the screen with the problem [eventId] already chosen */
        fun forProblem(eventId: String?) = EweTreatmentDialogFragment().apply { arguments = Bundle().apply { putString(ARG_EVENT, eventId) } }

        private val PLACES = listOf(R.string.place_pen, R.string.place_pasture, R.string.place_barn)
        //the key that TreatmentForm uses, one for each kind
        private const val LAST_PRODUCT_PREFIX = "treatment_last_product_"
        private const val STATE_TYPE = "type"
        private const val STATE_NEXT = "next"
        private const val STATE_PLACE = "place"
        private const val STATE_EVENTS = "events"
    }
}
