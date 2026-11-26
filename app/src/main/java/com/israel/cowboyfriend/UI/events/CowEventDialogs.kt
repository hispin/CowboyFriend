package com.israel.cowboyfriend.UI.events

import android.Manifest
import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.location.LocationManager
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.DatePicker
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.FragmentActivity
import com.google.android.material.chip.ChipGroup
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.CalvingDialogFragment
import com.israel.cowboyfriend.classes.Attack
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.LeftHerd
import com.israel.cowboyfriend.global.LEFT_HERD_TYPE
import com.israel.cowboyfriend.global.WEANED_TYPE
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
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.EventLabels
import com.israel.cowboyfriend.global.SHARED_PREF_FILE_NAME
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The windows that add to an animal: the menu of the "+ event" chip of the card, the choice of the kind of event and its form (a medical
 * problem, an injury, an attack, a death), the form of a treatment or a vaccine, and the question that closes an event. they are shown from the
 * cattle tour screen and from the history of the animal, and they save through the view model, so the card and the history show the change at
 * once, also without a network. [dictate] fills a field from the voice (the cattle tour screen asks for the microphone permission first); when it is
 * null the microphone badges are hidden.
 */
class CowEventDialogs(
    private val activity: FragmentActivity,
    private val viewModel: MyViewModelSupbase,
    private val dictate: ((EditText) -> Unit)? = null
) {

    //the kinds of event that can be added from the card (a calving is not an event: it is added by its own screen, in the next stage)
    private enum class Kind { MEDICAL, INJURY, ATTACK, DEATH, PREGNANCY, ABORTION }

    //one row of a choice list
    private class PickRow(val iconRes: Int, val titleRes: Int, val hintRes: Int, val onClick: () -> Unit)

    private val dayFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)

    private fun numberOf(cow: Cow): String = activity.getString(R.string.card_cow_number, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))

    // ----- the menu of the "+ event" chip -----
    /** what can be added to [cow]: an event, a treatment (not for a dead animal), and the history (not when [withHistory] is false) */
    fun showActions(cow: Cow, withHistory: Boolean = true) {
        val rows = ArrayList<PickRow>()
        if (!cow.isCorpse) {
            //a pregnant mother: "calving" is the first action, with the same choice as the calving row of the event menu
            if (cow is Mom && PregnancyEvents.isPregnant(cow)) rows.add(PickRow(R.drawable.ic_chip_cow, R.string.event_calving, R.string.event_kind_calving_hint) { showCalvingChoice(cow) })
            rows.add(PickRow(R.drawable.ic_chip_health, R.string.action_event, R.string.action_event_hint) { showAddEvent(cow) })
            rows.add(PickRow(R.drawable.ic_chip_note, R.string.action_treatment, R.string.action_treatment_hint) { showAddTreatment(cow) })
            //a calf that is not weaned yet: "weaned" (its mother stops being a calving mother)
            if (cow is Calf && !cow.isWeaned()) {
                rows.add(PickRow(R.drawable.ic_chip_cow, R.string.action_weaned, R.string.action_weaned_hint) { confirmWeaned(cow) })
            }
            //the stages that the user moves an animal to (the document "טבלת המעברים"): a breeding calf is made a bull, a breeding calf or a bull is castrated
            val stage = com.israel.cowboyfriend.global.CowLabels.typeIndex(cow.cowType)
            //a heifer or a breeding calf that has a mother may have been weaned by mistake: "undo weaning" makes it a nursing calf again
            if ((stage == com.israel.cowboyfriend.global.CowLabels.TYPE_HEIFER || stage == com.israel.cowboyfriend.global.CowLabels.TYPE_BREEDING_CALF) && (cow.momId != null || cow.number_mom != null)) {
                rows.add(PickRow(R.drawable.ic_chip_cow, R.string.action_unweaned, R.string.action_unweaned_hint) { confirmUnweaned(cow) })
            }
            if (stage == com.israel.cowboyfriend.global.CowLabels.TYPE_BREEDING_CALF) {
                rows.add(PickRow(R.drawable.ic_chip_tag, R.string.action_make_bull, R.string.action_make_bull_hint) { confirmStage(cow, com.israel.cowboyfriend.global.CowLabels.TYPE_BULL) })
            }
            if (stage == com.israel.cowboyfriend.global.CowLabels.TYPE_BREEDING_CALF || stage == com.israel.cowboyfriend.global.CowLabels.TYPE_BULL) {
                rows.add(PickRow(R.drawable.ic_chip_cow, R.string.action_castrate, R.string.action_castrate_hint) { confirmStage(cow, com.israel.cowboyfriend.global.CowLabels.TYPE_STEER) })
            }
            //fixing the status: for an animal that was already in the herd, or a mistake
            rows.add(PickRow(R.drawable.ic_chip_note, R.string.action_fix_status, R.string.action_fix_status_hint) { showFixStatus(cow) })
            //any living animal can leave the herd (sold, given away...): it is taken out of the list
            rows.add(PickRow(R.drawable.ic_chip_warning, R.string.action_leave_herd, R.string.action_leave_herd_hint) { showLeaveHerd(cow) })
        }
        //the history is not a row of the list: it is a small link at the end of the title line (it is a place to look, not something to add)
        showPicker(
            activity.getString(R.string.actions_title, numberOf(cow)), rows,
            if (withHistory) activity.getString(R.string.action_history) to { showHistory(cow) } else null
        )
    }

    // ----- weaned, and the exit from the herd -----

    //a question with a yes button; [onYes] runs when it is pressed
    private fun confirmAction(title: String, message: String, yesRes: Int, onYes: () -> Unit) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).text = title
        content.findViewById<TextView>(R.id.tvConfirmMessage).text = message
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(yesRes)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = newDialog(content, 0.9f, null)
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            onYes()
        }
        dialog.show()
    }

    /**
     * the user moves [cow] to the stage [type] ("make it a bull", "castration", or the choice of "fix the status"): a question first, then the type is changed
     * (saved on the phone and sent). the stages that the events and the age decide still follow them afterwards
     */
    private fun confirmStage(cow: Cow, type: Int) {
        val names = activity.resources.getStringArray(R.array.cow_type)
        val number = numberOf(cow)
        val (title, message, yesRes) = when (type) {
            com.israel.cowboyfriend.global.CowLabels.TYPE_BULL -> Triple(
                activity.getString(R.string.make_bull_confirm_title, number), activity.getString(R.string.make_bull_confirm_message), R.string.make_bull_confirm_yes
            )
            com.israel.cowboyfriend.global.CowLabels.TYPE_STEER -> Triple(
                activity.getString(R.string.castrate_confirm_title, number), activity.getString(R.string.castrate_confirm_message), R.string.castrate_confirm_yes
            )
            else -> Triple(
                activity.getString(R.string.fix_status_confirm_title, names.getOrNull(type).orEmpty()),
                activity.getString(R.string.fix_status_confirm_message, number),
                R.string.fix_status_confirm_yes
            )
        }
        confirmAction(title, message, yesRes) {
            viewModel.dbSetStage(cow, type, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    Toast.makeText(activity, if (result == 1) R.string.status_changed else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    //"fix the status": the list of the stages in the order that they are read (the one that the animal has now is not offered), then the question
    private fun showFixStatus(cow: Cow) {
        val names = activity.resources.getStringArray(R.array.cow_type)
        val current = com.israel.cowboyfriend.global.CowLabels.typeIndex(cow.cowType)
        val rows = com.israel.cowboyfriend.global.CowLabels.DISPLAY_ORDER.filter { it != current }.map { type ->
            PickRow(R.drawable.ic_chip_cow, stageTitleRes(type), R.string.action_fix_status_hint) { confirmStage(cow, type) }
        }
        showPicker(activity.getString(R.string.fix_status_title, numberOf(cow)), rows)
    }

    //the title of a stage in the list of "fix the status" (the names are the items of the array cow_type, in the order of the positions)
    private fun stageTitleRes(type: Int): Int = when (type) {
        com.israel.cowboyfriend.global.CowLabels.TYPE_CALF -> R.string.stage_calf
        com.israel.cowboyfriend.global.CowLabels.TYPE_BREEDING_CALF -> R.string.stage_breeding_calf
        com.israel.cowboyfriend.global.CowLabels.TYPE_HEIFER -> R.string.stage_heifer
        com.israel.cowboyfriend.global.CowLabels.TYPE_FIRST_COW -> R.string.stage_first_cow
        com.israel.cowboyfriend.global.CowLabels.TYPE_COW -> R.string.stage_cow
        com.israel.cowboyfriend.global.CowLabels.TYPE_BULL -> R.string.stage_bull
        else -> R.string.stage_steer
    }

    //undo a weaning: a question, then the animal is a calf again (see MyViewModelSupbase.dbUnwean)
    private fun confirmUnweaned(cow: Cow) {
        confirmAction(
            activity.getString(R.string.unweaned_confirm_title), activity.getString(R.string.unweaned_confirm_message, numberOf(cow)), R.string.unweaned_confirm_yes
        ) {
            viewModel.dbUnwean(cow, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    Toast.makeText(activity, if (result == 1) R.string.unweaned_saved else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    //the calf is weaned today: it is saved, and its mother is not "calving" any more (the list works the marks out again)
    private fun confirmWeaned(calf: Calf) {
        //a weaned calf becomes a heifer or a breeding calf by its gender: without a gender it cannot be weaned
        if (com.israel.cowboyfriend.global.CowLabels.genderIndex(calf.gender) < 0) {
            Toast.makeText(activity, R.string.weaned_need_gender, Toast.LENGTH_LONG).show()
            return
        }
        confirmAction(
            activity.getString(R.string.weaned_confirm_title), activity.getString(R.string.weaned_confirm_message, numberOf(calf)), R.string.weaned_confirm_yes
        ) {
            calf.weanedAt = System.currentTimeMillis()
            viewModel.dbUpdateCowDetails(calf, WEANED_TYPE, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    Toast.makeText(activity, if (result == 1) R.string.weaned_saved else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    //why the animal leaves the herd, then the question, then it is taken out of the list (a death is not here: it is the event "death")
    private fun showLeaveHerd(cow: Cow) {
        showPicker(
            activity.getString(R.string.leave_herd_title, numberOf(cow)),
            listOf(
                PickRow(R.drawable.ic_chip_warning, R.string.leave_herd_sold, R.string.leave_herd_sold_hint) { confirmLeaveHerd(cow, LeftHerd.SOLD, R.string.leave_herd_sold) },
                PickRow(R.drawable.ic_chip_warning, R.string.leave_herd_given, R.string.leave_herd_given_hint) { confirmLeaveHerd(cow, LeftHerd.GIVEN, R.string.leave_herd_given) },
                PickRow(R.drawable.ic_chip_warning, R.string.leave_herd_other, R.string.leave_herd_other_hint) { confirmLeaveHerd(cow, LeftHerd.OTHER, R.string.leave_herd_other) }
            )
        )
    }

    private fun confirmLeaveHerd(cow: Cow, reason: String, reasonRes: Int) {
        confirmAction(
            activity.getString(R.string.leave_herd_confirm_title),
            activity.getString(R.string.leave_herd_confirm_message, numberOf(cow), activity.getString(reasonRes)),
            R.string.leave_herd_confirm_yes
        ) {
            cow.leftHerdAt = System.currentTimeMillis()
            cow.leftHerdReason = reason
            viewModel.dbUpdateCowDetails(cow, LEFT_HERD_TYPE, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    Toast.makeText(activity, if (result == 1) R.string.leave_herd_saved else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
                }
            })
        }
    }

    /** the history screen of [cow] */
    fun showHistory(cow: Cow) {
        val id = cow.id ?: return
        CowHistoryDialogFragment.newInstance(id).show(activity.supportFragmentManager, "CowHistoryDialogFragment")
    }

    /** the choice of the kind of event, then its form */
    fun showAddEvent(cow: Cow) {
        val rows = ArrayList<PickRow>()
        //a calving is not an event of the table events: it is a calving (with its calf, or without one), recorded by its own screens. it is the first
        //row of a mother, because it is what is recorded most
        if (cow is Mom && !cow.isCorpse) {
            rows.add(PickRow(R.drawable.ic_chip_cow, R.string.event_calving, R.string.event_kind_calving_hint) { showCalvingChoice(cow) })
        }
        rows.add(PickRow(R.drawable.ic_chip_health, R.string.event_medical_problem, R.string.event_kind_medical_hint) { showEventForm(cow, Kind.MEDICAL) })
        rows.add(PickRow(R.drawable.ic_chip_warning, R.string.event_injury, R.string.event_kind_injury_hint) { showEventForm(cow, Kind.INJURY) })
        rows.add(PickRow(R.drawable.ic_chip_warning, R.string.event_attack, R.string.event_kind_attack_hint) { showEventForm(cow, Kind.ATTACK) })
        //a pregnancy only for a mother that is not pregnant, a suspected abortion only for one that is (see PregnancyEvents)
        if (PregnancyEvents.canAddPregnancy(cow)) {
            rows.add(PickRow(R.drawable.ic_chip_cow, R.string.event_pregnancy, R.string.event_kind_pregnancy_hint) { showEventForm(cow, Kind.PREGNANCY) })
        }
        if (PregnancyEvents.canAddSuspectedAbortion(cow)) {
            rows.add(PickRow(R.drawable.ic_chip_warning, R.string.event_suspected_abortion, R.string.event_kind_abortion_hint) { showEventForm(cow, Kind.ABORTION) })
        }
        //the death is the last row: it is the one that is hard to take back
        rows.add(PickRow(R.drawable.ic_chip_skull, R.string.event_death, R.string.event_kind_death_hint) { showEventForm(cow, Kind.DEATH) })
        showPicker(activity.getString(R.string.event_picker_title), rows)
    }

    // ----- a calving -----
    //what was born: a live calf (the new cow screen registers it, with the mother already chosen), a dead calf or an abortion (a calving without a calf)
    private fun showCalvingChoice(cow: Cow) {
        val id = cow.id ?: return
        showPicker(
            activity.getString(R.string.calving_choice_title, numberOf(cow)),
            listOf(
                PickRow(R.drawable.ic_chip_cow, R.string.calving_choice_alive, R.string.calving_choice_alive_hint) {
                    //the registration of the calf is the screen of the calving: it opens with the mother, who cannot be changed there
                    CalvingDialogFragment.newInstance(id).show(activity.supportFragmentManager, "CalvingDialogFragment")
                },
                PickRow(R.drawable.ic_chip_skull, R.string.calving_choice_dead, R.string.calving_choice_dead_hint) {
                    showCalvingWithoutCalf(cow, CalvingOutcome.DEAD)
                },
                PickRow(R.drawable.ic_chip_warning, R.string.calving_choice_aborted, R.string.calving_choice_aborted_hint) {
                    showCalvingWithoutCalf(cow, CalvingOutcome.ABORTED)
                }
            )
        )
    }

    //the window of a calving without a calf (the window of the dead calf of the edit window): how the calving went, and then it is recorded
    private fun showCalvingWithoutCalf(cow: Cow, outcome: CalvingOutcome) {
        val cowId = cow.id ?: return
        val aborted = outcome == CalvingOutcome.ABORTED
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_calving_dead, null, false)
        content.findViewById<TextView>(R.id.tvCalvingDeadTitle).setText(if (aborted) R.string.calving_aborted_title else R.string.calving_dead_title)
        content.findViewById<TextView>(R.id.tvCalvingDeadMessage).text =
            activity.getString(if (aborted) R.string.calving_aborted_message else R.string.calving_dead_message, com.israel.cowboyfriend.global.CowLabels.cowIdLabel(cow))
        content.findViewById<TextView>(R.id.btnCalvingDeadSave).setText(if (aborted) R.string.calving_aborted_save else R.string.calving_dead_save)

        //one chip for every level of the difficulty; the chosen one is rust
        var difficulty = CalvingDifficulty.NONE
        val group = content.findViewById<ViewGroup>(R.id.cgCalvingDeadDifficulty)
        CalvingDifficulty.LABELS.forEachIndexed { level, labelRes ->
            group.addView(choiceChip(activity.getString(labelRes), level == difficulty) {
                difficulty = level
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == level
            })
        }

        val dialog = newDialog(content, 0.92f, null)
        val btnSave = content.findViewById<View>(R.id.btnCalvingDeadSave)
        val btnCancel = content.findViewById<View>(R.id.btnCalvingDeadCancel)
        btnCancel.setOnClickListener { dialog.dismiss() }
        btnSave.setOnClickListener {
            //one tap records one calving: the buttons wait for the answer
            btnSave.isEnabled = false
            btnCancel.isEnabled = false
            viewModel.dbRecordCalvingWithoutCalf(cowId, outcome, difficulty) { count ->
                if (count != null) {
                    dialog.dismiss()
                    Toast.makeText(activity, if (aborted) R.string.calving_aborted_saved else R.string.calving_dead_saved, Toast.LENGTH_SHORT).show()
                    viewModel.tours.dbLoadTourState()
                } else {
                    btnSave.isEnabled = true
                    btnCancel.isEnabled = true
                    Toast.makeText(activity, R.string.calving_dead_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
        dialog.show()
    }

    //[link] (its text and what it does) is a small underlined link at the end of the title line; none when it is null
    private fun showPicker(title: String, rows: List<PickRow>, link: Pair<String, () -> Unit>? = null) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_pick_list, null, false)
        val titleView = content.findViewById<TextView>(R.id.tvPickTitle)
        titleView.text = title
        val list = content.findViewById<ViewGroup>(R.id.llPickList)
        val dialog = newDialog(content, 0.92f, null)
        if (link != null) {
            val linkView = content.findViewById<TextView>(R.id.tvPickLink)
            linkView.text = link.first
            linkView.paintFlags = linkView.paintFlags or android.graphics.Paint.UNDERLINE_TEXT_FLAG
            linkView.visibility = View.VISIBLE
            linkView.setOnClickListener {
                dialog.dismiss()
                link.second()
            }
            //the title moves to the start of the line (the link is at its end) and does not run under the link
            titleView.gravity = android.view.Gravity.START or android.view.Gravity.CENTER_VERTICAL
            titleView.setPaddingRelative(0, 0, (92 * activity.resources.displayMetrics.density).toInt(), 0)
            //a little smaller, so a title with the number and the year of birth stays on one line next to the link
            titleView.textSize = 19f
        }
        for (row in rows) {
            val view = LayoutInflater.from(activity).inflate(R.layout.item_action_row, list, false)
            view.findViewById<ImageView>(R.id.ivActionIcon).setImageResource(row.iconRes)
            view.findViewById<TextView>(R.id.tvActionTitle).setText(row.titleRes)
            view.findViewById<TextView>(R.id.tvActionHint).setText(row.hintRes)
            view.setOnClickListener {
                dialog.dismiss()
                row.onClick()
            }
            list.addView(view)
        }
        content.findViewById<View>(R.id.btnPickCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ----- the form of an event -----

    private fun showEventForm(cow: Cow, kind: Kind) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_event_form, null, false)
        val kindName = activity.getString(
            when (kind) {
                Kind.MEDICAL -> R.string.event_medical_problem
                Kind.INJURY -> R.string.event_injury
                Kind.ATTACK -> R.string.event_attack
                Kind.DEATH -> R.string.event_death
                Kind.PREGNANCY -> R.string.event_pregnancy
                Kind.ABORTION -> R.string.event_suspected_abortion
            }
        )
        content.findViewById<TextView>(R.id.tvEventFormTitle).text = activity.getString(R.string.title_with_number, kindName, numberOf(cow))
        //a pregnancy starts on the day of the mating (or the day it was found), so the day has its own title
        if (kind == Kind.PREGNANCY) content.findViewById<TextView>(R.id.tvEventDateLabel).setText(R.string.event_date_pregnancy)

        //pregnancy: the day the calving is expected is worked out from the day of the mating (until the user chooses another day or clears it)
        var expected: Long? = null
        var expectedByHand = false
        val tvExpected = content.findViewById<TextView>(R.id.tvEventExpected)
        val btnExpectedClear = content.findViewById<View>(R.id.btnEventExpectedClear)
        fun showExpected() {
            tvExpected.text = expected?.let { dayFormat.format(Date(it)) } ?: activity.getString(R.string.event_expected_none)
            btnExpectedClear.visibility = if (expected == null) View.GONE else View.VISIBLE
        }

        //the day: today by default, a tap opens the date window
        var day = System.currentTimeMillis()
        val tvDate = content.findViewById<TextView>(R.id.tvEventDate)
        tvDate.text = dayFormat.format(Date(day))
        content.findViewById<View>(R.id.llEventDate).setOnClickListener {
            pickDate(if (kind == Kind.PREGNANCY) R.string.event_date_pregnancy else R.string.event_date, day, allowPast = true, allowFuture = false, allowToday = true) {
                day = it
                tvDate.text = dayFormat.format(Date(day))
                if (kind == Kind.PREGNANCY && !expectedByHand) {
                    expected = Pregnancy.expectedFrom(day, Pregnancy.CATTLE_GESTATION_DAYS)
                    showExpected()
                }
            }
        }
        if (kind == Kind.PREGNANCY) {
            expected = Pregnancy.expectedFrom(day, Pregnancy.CATTLE_GESTATION_DAYS)
            showExpected()
            content.findViewById<View>(R.id.llEventExpected).setOnClickListener {
                pickDate(R.string.event_expected_label, expected ?: System.currentTimeMillis(), allowPast = true, allowFuture = true, allowToday = true) {
                    expected = it
                    expectedByHand = true
                    showExpected()
                }
            }
            btnExpectedClear.setOnClickListener {
                expected = null
                expectedByHand = true
                showExpected()
            }
        }

        //the fields of the kind: only its section is shown (a suspected abortion has only the day and the notes)
        val sections = mapOf(
            Kind.MEDICAL to content.findViewById<View>(R.id.llEventProblem),
            Kind.INJURY to content.findViewById<View>(R.id.llEventInjury),
            Kind.ATTACK to content.findViewById<View>(R.id.llEventAttack),
            Kind.DEATH to content.findViewById<View>(R.id.llEventDeath),
            Kind.PREGNANCY to content.findViewById<View>(R.id.llEventPregnancy)
        )
        sections[kind]?.visibility = View.VISIBLE

        //medical problem: one of the list, "other" asks for a text
        var problem: String? = null
        val etProblemOther = content.findViewById<EditText>(R.id.etEventProblemOther)
        if (kind == Kind.MEDICAL) {
            val group = content.findViewById<ChipGroup>(R.id.cgEventProblem)
            //"pregnant" is a state and not a problem: it is not in the list of the medical problems (a pregnancy is an event of its own)
            val choices = HealthIssues.CATALOG.filter { it.code != HealthEvents.PREGNANT }
                .map { it.code to activity.getString(it.labelRes) } + (HealthIssues.OTHER_CODE to activity.getString(R.string.health_other))
            val chips = ArrayList<Pair<String, TextView>>()
            for ((code, label) in choices) {
                val chip = choiceChip(label, false) {
                    problem = if (problem == code) null else code
                    chips.forEach { (c, view) -> view.isSelected = c == problem }
                    etProblemOther.visibility = if (problem == HealthIssues.OTHER_CODE) View.VISIBLE else View.GONE
                }
                chips.add(code to chip)
                group.addView(chip)
            }
        }

        //attack: who attacked, one of the list (or none), "other" asks for a text
        var predator: String? = null
        val etPredatorOther = content.findViewById<EditText>(R.id.etEventPredatorOther)
        if (kind == Kind.ATTACK) {
            val group = content.findViewById<ChipGroup>(R.id.cgEventPredator)
            val choices = EventLabels.PREDATORS.map { it.first to activity.getString(it.second) } +
                (HealthIssues.OTHER_CODE to activity.getString(R.string.health_other))
            val chips = ArrayList<Pair<String, TextView>>()
            for ((code, label) in choices) {
                val chip = choiceChip(label, false) {
                    predator = if (predator == code) null else code
                    chips.forEach { (c, view) -> view.isSelected = c == predator }
                    etPredatorOther.visibility = if (predator == HealthIssues.OTHER_CODE) View.VISIBLE else View.GONE
                }
                chips.add(code to chip)
                group.addView(chip)
            }
        }

        val etNotes = content.findViewById<EditText>(R.id.etEventNotes)
        bindMic(content.findViewById(R.id.ivEventMic), etNotes)
        val tvError = content.findViewById<TextView>(R.id.tvEventError)

        //the form is tall for the kinds that have a list of choices and short for the others
        val height = when (kind) {
            Kind.MEDICAL -> 0.9f
            Kind.ATTACK -> 0.82f
            Kind.INJURY -> 0.76f
            Kind.PREGNANCY -> 0.8f
            Kind.DEATH -> 0.66f
            Kind.ABORTION -> 0.6f
        }
        val dialog = newDialog(content, 0.94f, height)
        content.findViewById<View>(R.id.btnEventCancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnEventSave).setOnClickListener {
            val openedAt = dayToMillis(day)
            val event: Event = when (kind) {
                Kind.MEDICAL -> {
                    val code = problem
                    if (code == null) {
                        showError(tvError, R.string.event_problem_required)
                        return@setOnClickListener
                    }
                    MedicalProblem(null, openedAt, healthIssueCode = HealthIssues.build(setOf(code), etProblemOther.text.toString()).firstOrNull())
                }
                Kind.INJURY -> Injury(
                    null, openedAt,
                    bodyPart = text(content, R.id.etEventInjuryPart), cause = text(content, R.id.etEventInjuryCause)
                )
                Kind.ATTACK -> Attack(
                    null, openedAt,
                    predator = if (predator == HealthIssues.OTHER_CODE) etPredatorOther.text.toString().trim().takeIf { it.isNotEmpty() } else predator
                )
                Kind.DEATH -> Death(null, openedAt, cause = text(content, R.id.etEventDeathCause))
                //the pregnancy starts on the day of the mating, and the day of the calving is the one that was worked out or chosen
                Kind.PREGNANCY -> Pregnancy(null, openedAt, matingDate = openedAt, expectedCalvingDate = expected)
                //the suspicion is about the pregnancy that goes on (an animal that has only the old mark "pregnant" has no pregnancy event to point to)
                Kind.ABORTION -> SuspectedAbortion(null, openedAt, pregnancyId = PregnancyEvents.openPregnancy(cow)?.id)
            }
            event.description = etNotes.text.toString().trim().takeIf { it.isNotEmpty() }
            //where it happened: the phone's place (an injury, an attack and a death are in the field), or the place the animal was seen
            if (kind == Kind.INJURY || kind == Kind.ATTACK || kind == Kind.DEATH) whereItHappened(cow)?.let {
                event.latitude = it.first
                event.longitude = it.second
            }
            val save = {
                dialog.dismiss()
                viewModel.dbAddEvent(cow, event, savedToast(R.string.event_saved))
            }
            //a death is the one event that is hard to take back, so it is asked first
            if (kind == Kind.DEATH) confirmDeath(cow, save) else save()
        }
        dialog.show()
    }

    //the question before a death is recorded
    private fun confirmDeath(cow: Cow, onYes: () -> Unit) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.event_death_confirm_title)
        content.findViewById<TextView>(R.id.tvConfirmMessage).text = activity.getString(R.string.event_death_confirm_message, numberOf(cow))
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.event_death_confirm_yes)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = newDialog(content, 0.9f, null)
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            onYes()
        }
        dialog.show()
    }

    /** the question that closes [event] of [cow] (it is over), and then it is closed; [onClosed] is called when it was saved on the phone */
    fun confirmCloseEvent(cow: Cow, event: Event, onClosed: () -> Unit = {}) {
        //a suspected abortion is not "over": it is decided (the abortion is confirmed, or the suspicion is ruled out)
        if (event is SuspectedAbortion) {
            resolveAbortion(cow, event, onClosed)
            return
        }
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.history_close_event)
        content.findViewById<TextView>(R.id.tvConfirmMessage).text =
            activity.getString(R.string.history_close_event_message, EventLabels.title(activity, event), numberOf(cow))
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.history_close_event)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val dialog = newDialog(content, 0.9f, null)
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            dialog.dismiss()
            viewModel.dbCloseEvent(cow, event, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    if (result == 1) {
                        Toast.makeText(activity, R.string.event_closed, Toast.LENGTH_SHORT).show()
                        viewModel.tours.dbLoadTourState()
                        onClosed()
                    }
                }
            })
        }
        dialog.show()
    }

    //the question that decides a suspected abortion: confirmed (the pregnancy ends too) or ruled out (the pregnancy goes on); a tap outside asks nothing
    private fun resolveAbortion(cow: Cow, event: SuspectedAbortion, onDone: () -> Unit) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_confirm, null, false)
        content.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.abortion_resolve_title)
        content.findViewById<TextView>(R.id.tvConfirmMessage).text = activity.getString(R.string.abortion_resolve_message, numberOf(cow))
        content.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.abortion_confirmed)
        content.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.abortion_ruled_out)
        val dialog = newDialog(content, 0.9f, null)
        fun decide(confirmed: Boolean) {
            dialog.dismiss()
            viewModel.dbResolveSuspectedAbortion(cow, event, confirmed, object : CowRepositoryCB {
                override fun onRequestResult(result: Int) {
                    if (result == 1) {
                        Toast.makeText(activity, R.string.event_closed, Toast.LENGTH_SHORT).show()
                        viewModel.tours.dbLoadTourState()
                        onDone()
                    }
                }
            })
        }
        content.findViewById<View>(R.id.btnConfirmYes).setOnClickListener { decide(true) }
        content.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { decide(false) }
        dialog.show()
    }

    // ----- the form of a treatment -----

    /** the form of a new treatment or vaccine of [cow]; with [forEvent] the problem it is for is already chosen */
    fun showAddTreatment(cow: Cow, forEvent: Event? = null) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_treatment_form, null, false)
        content.findViewById<TextView>(R.id.tvTreatmentTitle).text =
            activity.getString(R.string.title_with_number, activity.getString(R.string.action_treatment), numberOf(cow))
        val prefs = activity.getSharedPreferences(SHARED_PREF_FILE_NAME, Context.MODE_PRIVATE)

        //what was done: a vaccine when it is not for a problem, a medicine when it is
        var type = if (forEvent == null) TreatmentType.VACCINE else TreatmentType.MEDICINE
        val etProduct = content.findViewById<EditText>(R.id.etTreatmentProduct)
        val etDose = content.findViewById<EditText>(R.id.etTreatmentDose)
        //the product that was used the last time for this kind is the start of the field (the app remembers it); a text that the user wrote stays
        var autoFilled = ""
        fun rememberedProduct(of: TreatmentType): String = prefs.getString(LAST_PRODUCT_PREFIX + of.stored, "").orEmpty()
        fun fillProduct() {
            if (etProduct.text.toString().trim() == autoFilled) {
                autoFilled = rememberedProduct(type)
                etProduct.setText(autoFilled)
            }
        }
        autoFilled = rememberedProduct(type)
        etProduct.setText(autoFilled)

        val typeChips = ArrayList<Pair<TreatmentType, TextView>>()
        val typeGroup = content.findViewById<ChipGroup>(R.id.cgTreatmentType)
        for (candidate in TreatmentType.entries) {
            val chip = choiceChip(EventLabels.treatmentType(activity, candidate), candidate == type) {
                type = candidate
                typeChips.forEach { (t, view) -> view.isSelected = t == type }
                fillProduct()
            }
            typeChips.add(candidate to chip)
            typeGroup.addView(chip)
        }

        //the day it was given: today by default, never in the future
        var day = System.currentTimeMillis()
        val tvDate = content.findViewById<TextView>(R.id.tvTreatmentDate)
        tvDate.text = dayFormat.format(Date(day))
        content.findViewById<View>(R.id.llTreatmentDate).setOnClickListener {
            pickDate(R.string.event_date, day, allowPast = true, allowFuture = false, allowToday = true) {
                day = it
                tvDate.text = dayFormat.format(Date(day))
            }
        }

        //where the animal is: a quick choice (the pen, the pasture, the barn) writes it in the field, and the field can be written by hand;
        //a quick choice is shown as chosen while the field says the same
        val etLocation = content.findViewById<EditText>(R.id.etTreatmentLocation)
        val placeChips = ArrayList<TextView>()
        val placeGroup = content.findViewById<ChipGroup>(R.id.cgTreatmentLocation)
        for (placeRes in listOf(R.string.place_pen, R.string.place_pasture, R.string.place_barn)) {
            val label = activity.getString(placeRes)
            val chip = choiceChip(label, false) { etLocation.setText(label) }
            placeChips.add(chip)
            placeGroup.addView(chip)
        }
        etLocation.doAfterTextChanged { typed -> placeChips.forEach { it.isSelected = it.text.toString() == typed?.toString()?.trim() } }

        //the problems of the animal that are open: the treatment can be for one or more of them
        val chosenEvents = LinkedHashSet<Event>()
        forEvent?.let { chosenEvents.add(it) }
        val openProblems = cow.events.filter { it.isOpen() && it.isProblem() }
        if (openProblems.isNotEmpty()) {
            content.findViewById<View>(R.id.llTreatmentEvents).visibility = View.VISIBLE
            val group = content.findViewById<ChipGroup>(R.id.cgTreatmentEvents)
            for (problem in openProblems) {
                val label = EventLabels.title(activity, problem) + " · " + dayFormat.format(Date(problem.openedAt)).substring(0, 5)
                group.addView(choiceChip(label, problem in chosenEvents) { chip ->
                    if (!chosenEvents.remove(problem)) chosenEvents.add(problem)
                    chip.isSelected = problem in chosenEvents
                })
            }
        }

        //the next dose: a day in the future (optional), the cross clears it
        var nextDose: Long? = null
        val tvNext = content.findViewById<TextView>(R.id.tvTreatmentNextDose)
        val btnClear = content.findViewById<View>(R.id.btnTreatmentNextDoseClear)
        fun showNext() {
            tvNext.text = nextDose?.let { dayFormat.format(Date(it)) } ?: activity.getString(R.string.treatment_next_dose_none)
            btnClear.visibility = if (nextDose == null) View.GONE else View.VISIBLE
        }
        showNext()
        content.findViewById<View>(R.id.llTreatmentNextDose).setOnClickListener {
            pickDate(R.string.treatment_next_dose, nextDose ?: System.currentTimeMillis(), allowPast = false, allowFuture = true, allowToday = false) {
                nextDose = it
                showNext()
            }
        }
        btnClear.setOnClickListener {
            nextDose = null
            showNext()
        }

        val etNotes = content.findViewById<EditText>(R.id.etTreatmentNotes)
        bindMic(content.findViewById(R.id.ivTreatmentMic), etNotes)
        val tvError = content.findViewById<TextView>(R.id.tvTreatmentError)

        val dialog = newDialog(content, 0.94f, 0.9f)
        content.findViewById<View>(R.id.btnTreatmentCancel).setOnClickListener { dialog.dismiss() }
        content.findViewById<View>(R.id.btnTreatmentSave).setOnClickListener {
            val product = etProduct.text.toString().trim()
            if (product.isEmpty()) {
                showError(tvError, R.string.treatment_product_required)
                return@setOnClickListener
            }
            val events = chosenEvents.toList()
            val treatment = Treatment(
                type = type,
                date = dayToMillis(day),
                productName = product,
                dose = etDose.text.toString().trim().takeIf { it.isNotEmpty() },
                eventIds = events.mapNotNull { it.id },
                //the problem it is for: the code of the first medical problem (the others are in the events that it points to)
                healthIssueCode = events.filterIsInstance<MedicalProblem>().firstNotNullOfOrNull { it.healthIssueCode },
                nextDoseDate = nextDose,
                notes = etNotes.text.toString().trim().takeIf { it.isNotEmpty() },
                location = etLocation.text.toString().trim().takeIf { it.isNotEmpty() }
            )
            //the product is remembered for the next time of the same kind
            prefs.edit().putString(LAST_PRODUCT_PREFIX + type.stored, product).apply()
            dialog.dismiss()
            viewModel.dbAddTreatment(cow, treatment, savedToast(R.string.treatment_saved))
        }
        dialog.show()
    }

    // ----- helpers -----

    //the callback of a save: a short message when it was saved on the phone, and the tour bar is read again (a cow was changed)
    private fun savedToast(messageRes: Int) = object : CowRepositoryCB {
        override fun onRequestResult(result: Int) {
            if (result == 1) {
                Toast.makeText(activity, messageRes, Toast.LENGTH_SHORT).show()
                viewModel.tours.dbLoadTourState()
            } else {
                Toast.makeText(activity, R.string.history_save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    //the microphone badge of a notes field: dictation when the screen offers it, hidden otherwise
    private fun bindMic(mic: View, target: EditText) {
        val dictation = dictate
        if (dictation == null) {
            mic.visibility = View.GONE
        } else {
            mic.setOnClickListener { dictation(target) }
        }
    }

    private fun showError(view: TextView, messageRes: Int) {
        view.setText(messageRes)
        view.visibility = View.VISIBLE
    }

    //the text of a field, or null when it is empty
    private fun text(content: View, id: Int): String? = content.findViewById<EditText>(id).text.toString().trim().takeIf { it.isNotEmpty() }

    //a chip of a choice (a smaller chip, the chosen one is rust): [onClick] gets the chip, so it can change its own state
    private fun choiceChip(label: String, selected: Boolean, onClick: (TextView) -> Unit): TextView =
        TextView(activity, null, 0, R.style.Ww_HealthChip).apply {
            text = label
            isSelected = selected
            setOnClickListener { onClick(this) }
        }

    //the moment of a day that was chosen: right now for today (so the order of the day is kept), noon for another day
    private fun dayToMillis(day: Long): Long {
        val chosen = Calendar.getInstance().apply { timeInMillis = day }
        val now = Calendar.getInstance()
        val today = chosen.get(Calendar.YEAR) == now.get(Calendar.YEAR) && chosen.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
        if (today) return now.timeInMillis
        chosen.set(Calendar.HOUR_OF_DAY, 12)
        chosen.set(Calendar.MINUTE, 0)
        chosen.set(Calendar.SECOND, 0)
        chosen.set(Calendar.MILLISECOND, 0)
        return chosen.timeInMillis
    }

    /**
     * the date window of the new cow screen (wheels in the app colors) with the title [titleRes]: [onPicked] gets the day that was chosen.
     * [allowFuture] lets the day be after today and [allowPast] before it ([allowToday] shows the "today" button)
     */
    private fun pickDate(titleRes: Int, initial: Long, allowPast: Boolean, allowFuture: Boolean, allowToday: Boolean, onPicked: (Long) -> Unit) {
        val content = LayoutInflater.from(activity).inflate(R.layout.dialog_date_picker, null, false)
        content.findViewById<TextView>(R.id.tvDateTitle).setText(titleRes)
        val picker = content.findViewById<DatePicker>(R.id.datePicker)
        val now = System.currentTimeMillis()
        if (!allowFuture) picker.maxDate = now
        if (!allowPast) picker.minDate = now - DAY_MILLIS
        val start = Calendar.getInstance().apply { timeInMillis = initial }
        picker.updateDate(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
        val dialog = newDialog(content, 0.94f, null)
        content.findViewById<View>(R.id.btnDateOk).setOnClickListener {
            onPicked(Calendar.getInstance().apply { set(picker.year, picker.month, picker.dayOfMonth) }.timeInMillis)
            dialog.dismiss()
        }
        val today = content.findViewById<View>(R.id.btnDateToday)
        if (allowToday) {
            today.setOnClickListener {
                onPicked(System.currentTimeMillis())
                dialog.dismiss()
            }
        } else {
            today.visibility = View.GONE
        }
        content.findViewById<View>(R.id.btnDateCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /**
     * where an injury, an attack or a death happened: the last place the phone knew in the last half hour (the permission to know it was asked
     * by the app), or else the place where the animal was last seen; null when neither is known
     */
    @SuppressLint("MissingPermission")
    private fun whereItHappened(cow: Cow): Pair<Double, Double>? {
        val allowed = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .any { ContextCompat.checkSelfPermission(activity, it) == PackageManager.PERMISSION_GRANTED }
        if (allowed) {
            val manager = activity.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            val last = manager?.getProviders(true)
                ?.mapNotNull { provider -> runCatching { manager.getLastKnownLocation(provider) }.getOrNull() }
                ?.maxByOrNull { it.time }
            if (last != null && System.currentTimeMillis() - last.time < RECENT_PLACE_MILLIS) return last.latitude to last.longitude
        }
        val latitude = cow.latitude
        val longitude = cow.longitude
        return if (latitude != null && longitude != null) latitude to longitude else null
    }

    //creates the window of a dialog in the style of the app: transparent background, dimmed screen, the width in percent
    private fun newDialog(content: View, widthFraction: Float, heightFraction: Float?): Dialog = Dialog(activity).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(content)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        DialogSizing.apply(this, widthFraction, heightFraction, if (heightFraction != null) 760 else 560)
        //the keyboard pushes the window up instead of covering the field
        window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window?.setDimAmount(0.55f)
    }

    private companion object {
        //the key (in the preferences of the app) of the product that was used the last time, one for each kind of treatment
        const val LAST_PRODUCT_PREFIX = "treatment_last_product_"
        const val DAY_MILLIS = 86_400_000L
        //how old the place of the phone may be to be used as the place of an event
        const val RECENT_PLACE_MILLIS = 30 * 60 * 1000L
    }
}
