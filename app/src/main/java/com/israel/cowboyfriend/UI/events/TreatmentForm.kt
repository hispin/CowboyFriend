package com.israel.cowboyfriend.UI.events

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.EditText
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentActivity
import com.google.android.material.chip.ChipGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.global.SHARED_PREF_FILE_NAME
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** what a treatment is recorded for: the title of its form, the open problems it can be for, and the save of what was filled */
class TreatmentTarget(val title: String, val problems: List<Event>, val save: (Treatment) -> Unit)

/**
 * The form of a new treatment or vaccine (dialog_treatment_form.xml), for one animal (from its card) or for the animals of a group (see
 * [TreatmentTarget]): the kind, the product and the dose, the day, where the animal is, the problem it is for, the next dose and the notes. with
 * [forEvent] the problem it is for is already chosen. [windows] gives the parts that all the forms of the events share
 */
class TreatmentForm(
    private val windows: CowEventDialogs,
    private val activity: FragmentActivity,
    private val target: TreatmentTarget,
    forEvent: Event? = null
) {

    private val content: View = com.israel.cowboyfriend.UI.helper.KeyboardKeys.follow(LayoutInflater.from(activity).inflate(R.layout.dialog_treatment_form, null, false))
    private val prefs = activity.getSharedPreferences(SHARED_PREF_FILE_NAME, Context.MODE_PRIVATE)
    private val etProduct: EditText = content.findViewById(R.id.etTreatmentProduct)
    private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    //what was done: a vaccine when it is not for a problem, a medicine when it is
    private var type = if (forEvent == null) TreatmentType.VACCINE else TreatmentType.MEDICINE
    //the product that was filled by the app (a text that the user wrote is not replaced)
    private var autoFilled = ""
    private var day = System.currentTimeMillis()
    private var nextDose: Long? = null
    private val chosenEvents = LinkedHashSet<Event>().apply { forEvent?.let { add(it) } }

    fun show() {
        content.findViewById<TextView>(R.id.tvTreatmentTitle).text = target.title
        autoFilled = rememberedProduct()
        etProduct.setText(autoFilled)
        bindType()
        bindDate()
        bindPlace()
        bindProblems()
        bindNextDose()
        windows.bindMic(content.findViewById(R.id.ivTreatmentMic), content.findViewById(R.id.etTreatmentNotes))
        val dialog = windows.newDialog(content, 0.94f, 0.9f)
        content.findViewById<View>(R.id.btnTreatmentCancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnTreatmentSave).setOnClickListener {
            val treatment = read() ?: return@setOnClickListener
            //the product is remembered for the next time of the same kind
            prefs.edit().putString(LAST_PRODUCT_PREFIX + type.stored, treatment.productName).apply()
            dialog.dismiss()
            target.save(treatment)
        }
        dialog.show()
    }

    //the product that was used the last time for this kind is the start of the field (the app remembers it)
    private fun rememberedProduct(): String = prefs.getString(LAST_PRODUCT_PREFIX + type.stored, "").orEmpty()

    private fun bindType() {
        val chips = ArrayList<Pair<TreatmentType, TextView>>()
        val group = content.findViewById<ChipGroup>(R.id.cgTreatmentType)
        for (candidate in TreatmentType.entries) {
            val chip = windows.choiceChip(EventLabels.treatmentType(activity, candidate), candidate == type) {
                type = candidate
                chips.forEach { (kind, view) -> view.isSelected = kind == type }
                if (etProduct.text.toString().trim() == autoFilled) {
                    autoFilled = rememberedProduct()
                    etProduct.setText(autoFilled)
                }
            }
            chips.add(candidate to chip)
            group.addView(chip)
        }
    }

    //the day it was given: today by default, never in the future
    private fun bindDate() {
        val tvDate = content.findViewById<TextView>(R.id.tvTreatmentDate)
        tvDate.text = dayFormat.format(Date(day))
        content.findViewById<View>(R.id.llTreatmentDate).setOnClickListener {
            windows.pickDate(R.string.event_date, day, allowPast = true, allowFuture = false, allowToday = true) {
                day = it
                tvDate.text = dayFormat.format(Date(day))
            }
        }
    }

    //where the animal is: a quick choice (the pen, the pasture, the barn) writes it in the field, and the field can be written by hand;
    //a quick choice is shown as chosen while the field says the same
    private fun bindPlace() {
        val field = content.findViewById<EditText>(R.id.etTreatmentLocation)
        val chips = ArrayList<TextView>()
        val group = content.findViewById<ChipGroup>(R.id.cgTreatmentLocation)
        for (placeRes in listOf(R.string.place_pen, R.string.place_pasture, R.string.place_barn)) {
            val label = activity.getString(placeRes)
            val chip = windows.choiceChip(label, false) { field.setText(label) }
            chips.add(chip)
            group.addView(chip)
        }
        field.doAfterTextChanged { typed -> chips.forEach { it.isSelected = it.text.toString() == typed?.toString()?.trim() } }
    }

    //the open problems of the animal: the treatment can be for one or more of them (a treatment of a group has none)
    private fun bindProblems() {
        if (target.problems.isEmpty()) return
        content.findViewById<View>(R.id.llTreatmentEvents).visibility = View.VISIBLE
        val group = content.findViewById<ChipGroup>(R.id.cgTreatmentEvents)
        for (problem in target.problems) {
            val label = EventLabels.title(activity, problem) + " · " + dayFormat.format(Date(problem.openedAt)).substring(0, 5)
            group.addView(windows.choiceChip(label, problem in chosenEvents) { chip ->
                if (!chosenEvents.remove(problem)) chosenEvents.add(problem)
                chip.isSelected = problem in chosenEvents
            })
        }
    }

    //the next dose: a day in the future (optional), the cross clears it
    private fun bindNextDose() {
        val tvNext = content.findViewById<TextView>(R.id.tvTreatmentNextDose)
        val btnClear = content.findViewById<View>(R.id.btnTreatmentNextDoseClear)
        fun showNext() {
            tvNext.text = nextDose?.let { dayFormat.format(Date(it)) } ?: activity.getString(R.string.treatment_next_dose_none)
            btnClear.visibility = if (nextDose == null) View.GONE else View.VISIBLE
        }
        showNext()
        content.findViewById<View>(R.id.llTreatmentNextDose).setOnClickListener {
            windows.pickDate(R.string.treatment_next_dose, nextDose ?: System.currentTimeMillis(), allowPast = false, allowFuture = true, allowToday = false) {
                nextDose = it
                showNext()
            }
        }
        btnClear.setOnClickListener {
            nextDose = null
            showNext()
        }
    }

    //what was filled; null (and the field says why) while there is no product
    private fun read(): Treatment? {
        val product = etProduct.text.toString().trim()
        if (product.isEmpty()) {
            windows.showError(content.findViewById(R.id.tvTreatmentError), R.string.treatment_product_required)
            return null
        }
        fun text(id: Int): String? = content.findViewById<EditText>(id).text.toString().trim().takeIf { it.isNotEmpty() }
        val events = chosenEvents.toList()
        return Treatment(
            type = type,
            date = windows.dayToMillis(day),
            productName = product,
            dose = text(R.id.etTreatmentDose),
            eventIds = events.mapNotNull { it.id },
            //the problem it is for: the code of the first medical problem (the others are in the events that it points to)
            healthIssueCode = events.filterIsInstance<MedicalProblem>().firstNotNullOfOrNull { it.healthIssueCode },
            nextDoseDate = nextDose,
            notes = text(R.id.etTreatmentNotes),
            location = text(R.id.etTreatmentLocation)
        )
    }

    private companion object {
        //the key (in the preferences of the app) of the product that was used the last time, one for each kind of treatment
        const val LAST_PRODUCT_PREFIX = "treatment_last_product_"
    }
}
