package com.israel.cowboyfriend.global

import android.content.Context
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Death
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthIssues
import com.israel.cowboyfriend.classes.Injury
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.SuspectedAbortion
import com.israel.cowboyfriend.classes.CheckResult
import com.israel.cowboyfriend.classes.PregnancyCheck
import com.israel.cowboyfriend.classes.TreatmentType

/**
 * The names of the events and the treatments in the language of the app. the events and the treatments keep codes (the same in every
 * language, so the reports do not depend on the language) and this object turns them into the texts that the card and the screens show
 */
object EventLabels {

    //the animals that attack the herd, as the saved codes and their names; any other text is a predator that was written by hand
    val PREDATORS = listOf("wolf" to R.string.predator_wolf, "jackal" to R.string.predator_jackal, "dog" to R.string.predator_dog)

    //the short name of an event: the problem for a medical problem, the kind for the others
    fun title(context: Context, event: Event): String = when (event) {
        is MedicalProblem -> event.healthIssueCode?.takeIf { it.isNotBlank() }
            ?.let { HealthIssues.labels(context, listOf(it)).first() }
            ?: context.getString(R.string.event_medical_problem)
        is Injury -> context.getString(R.string.event_injury)
        is Attack -> context.getString(R.string.event_attack)
        is Death -> context.getString(R.string.event_death)
        is Pregnancy -> context.getString(R.string.event_pregnancy)
        is SuspectedAbortion -> context.getString(R.string.event_suspected_abortion)
        //the result is a part of the name, so the card and the history show it at a glance: "pregnancy check: empty"
        is PregnancyCheck -> context.getString(R.string.title_pregnancy_check, context.getString(checkResultName(event.result)))
    }

    //the name of a result of a pregnancy check
    fun checkResultName(result: CheckResult): Int = when (result) {
        CheckResult.PREGNANT -> R.string.check_result_pregnant
        CheckResult.EMPTY -> R.string.check_result_empty
        CheckResult.UNCLEAR -> R.string.check_result_unclear
    }

    //the name of the kind of an event (a medical problem is "medical problem", whatever the problem is)
    fun kindName(context: Context, event: Event): String = when (event) {
        is MedicalProblem -> context.getString(R.string.event_medical_problem)
        else -> title(context, event)
    }

    //what the event adds to its name (the body part of an injury, who attacked, why it died, what the vet found), or null when there is nothing
    fun detail(context: Context, event: Event): String? {
        val parts = ArrayList<String>()
        val day = java.text.SimpleDateFormat("dd/MM/yy", java.util.Locale.US)
        when (event) {
            is Pregnancy -> {
                event.matingDate?.let { parts.add(context.getString(R.string.event_detail_mating, day.format(java.util.Date(it)))) }
                event.expectedCalvingDate?.let { parts.add(context.getString(R.string.event_detail_expected, day.format(java.util.Date(it)))) }
            }
            is SuspectedAbortion -> when (event.confirmed) {
                true -> parts.add(context.getString(R.string.event_detail_abortion_confirmed))
                false -> parts.add(context.getString(R.string.event_detail_abortion_ruled_out))
                null -> {}
            }
            is Injury -> {
                event.bodyPart?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
                event.cause?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            }
            is Attack -> predatorLabel(context, event.predator)?.let { parts.add(it) }
            is Death -> event.cause?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            is MedicalProblem -> event.diagnosis?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            //the result is in the title already
            is PregnancyCheck -> {}
        }
        event.description?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
    }

    //the name of a saved predator: a known code is translated, a text that was written by hand is shown as it is; null when it is empty
    fun predatorLabel(context: Context, predator: String?): String? {
        val text = predator?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val known = PREDATORS.firstOrNull { it.first == text.lowercase() }
        return if (known != null) context.getString(known.second) else text
    }

    //"vaccine · Bovilis": the kind of a treatment and its product (only the kind when there is no product)
    fun treatmentTitle(context: Context, treatment: com.israel.cowboyfriend.classes.Treatment): String =
        listOf(treatmentType(context, treatment.type), treatment.productName?.trim().orEmpty()).filter { it.isNotEmpty() }.joinToString(" · ")

    fun treatmentType(context: Context, type: TreatmentType): String = context.getString(
        when (type) {
            TreatmentType.VACCINE -> R.string.treatment_type_vaccine
            TreatmentType.MEDICINE -> R.string.treatment_type_medicine
            TreatmentType.PEST_CONTROL -> R.string.treatment_type_pest_control
            TreatmentType.ACTION -> R.string.treatment_type_action
        }
    )
}
