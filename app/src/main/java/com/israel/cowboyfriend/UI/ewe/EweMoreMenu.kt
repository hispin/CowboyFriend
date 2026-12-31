package com.israel.cowboyfriend.UI.ewe

import android.widget.Toast
import androidx.fragment.app.DialogFragment
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.ewe.EweFormDialogFragment.Companion.openEweForm
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.LeftHerd
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.LEFT_HERD_TYPE
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/** The menu "more" of the card of a ewe and of a lamb: what is done rarely. a weighing (of a ewe), the stage of her life, a weaning by mistake, and (in red) the exit from the flock */
class EweMoreMenu(private val card: DialogFragment, private val model: MyViewModelSupbase) {

    private val activity get() = card.requireActivity()

    fun show(ewe: Cow) = EwePicker.show(
        activity, model, nameOf(ewe),
        listOfNotNull(
            //the card of a lamb and of a ram has a button for it
            EwePicker.Row(activity.getString(R.string.weighing_chip_empty), activity.getString(R.string.ewe_more_weighing_hint)) { card.openEweForm(ewe, LambWeighingDialogFragment()) }
                .takeIf { card is EweCardDialogFragment && !activity.resources.getBoolean(R.bool.card_has_weighing) },
            EwePicker.Row(activity.getString(R.string.ewe_more_stage), if (ewe is Mom) activity.getString(R.string.ewe_more_stage_hint) else null) { pickStage(ewe) },
            //what a weaned one that stayed young is for
            EwePicker.Row(activity.getString(R.string.wean_change)) { com.israel.cowboyfriend.UI.WeanChoice.change(activity, model, ewe as Calf) }
                .takeIf { ewe is Calf && com.israel.cowboyfriend.classes.WeanedFor.labelRes(ewe) != null },
            EwePicker.Row(activity.getString(R.string.action_unweaned), activity.getString(R.string.action_unweaned_hint)) { askUnwean(ewe) }.takeIf { canUnwean(ewe) },
            EwePicker.Row(activity.getString(R.string.action_leave_herd), activity.getString(R.string.action_leave_herd_hint), serious = true) { pickReason(ewe) }
        )
    )

    private fun nameOf(ewe: Cow) = EweName.title(activity, ewe)

    // ----- a weaning by mistake -----

    //a young one that has a mother may have been weaned by mistake (the same rule as in the old menu of the list)
    private fun canUnwean(animal: Cow): Boolean =
        CowLabels.typeIndex(animal.cowType).let { it == CowLabels.TYPE_HEIFER || it == CowLabels.TYPE_BREEDING_CALF || com.israel.cowboyfriend.classes.WeanedFor.labelRes(animal) != null } &&
            (animal.momId != null || animal.number_mom != null)

    private fun askUnwean(animal: Cow) = EwePicker.ask(
        activity, model, activity.getString(R.string.unweaned_confirm_title), activity.getString(R.string.unweaned_confirm_message, EweName.of(activity, animal)),
        activity.getString(R.string.unweaned_confirm_yes), serious = false
    ) { model.dbUnwean(animal, said(R.string.unweaned_saved)) }

    // ----- the stage -----

    //only the stages of its sex (all of them when the sex is not known), without the one that it has now (a wrong sex is not fixed here)
    private fun pickStage(ewe: Cow) {
        val names = activity.resources.getStringArray(R.array.cow_type)
        val now = CowLabels.typeIndex(ewe.cowType)
        val rows = stagesOf(ewe).filter { it != now }.map { stage -> EwePicker.Row(names[stage]) { askStage(ewe, stage, names[stage]) } }
        EwePicker.show(activity, model, activity.getString(R.string.ewe_more_stage), rows, activity.getString(R.string.ewe_stage_now, CowLabels.typeLabel(activity, ewe.cowType)))
    }

    private fun askStage(ewe: Cow, stage: Int, name: String) = EwePicker.ask(
        activity, model, activity.getString(R.string.ewe_stage_question, name), activity.getString(R.string.ewe_stage_message, nameOf(ewe)),
        activity.getString(R.string.ewe_stage_yes), serious = false
    ) { model.dbSetStage(ewe, stage, said(R.string.ewe_stage_saved)) }

    // ----- the exit from the flock -----

    private fun pickReason(ewe: Cow) = EwePicker.show(
        activity, model, activity.getString(R.string.action_leave_herd),
        listOf(
            LeftHerd.SOLD to R.string.leave_herd_sold, LeftHerd.GIVEN to R.string.leave_herd_given, LeftHerd.OTHER to R.string.leave_herd_other
        ).map { (reason, name) -> EwePicker.Row(activity.getString(name)) { askLeave(ewe, reason, activity.getString(name)) } },
        activity.getString(R.string.ewe_leave_why)
    )

    private fun askLeave(ewe: Cow, reason: String, name: String) = EwePicker.ask(
        activity, model, activity.getString(R.string.leave_herd_confirm_title), activity.getString(R.string.leave_herd_confirm_message, nameOf(ewe), name),
        activity.getString(R.string.leave_herd_confirm_yes), serious = true
    ) {
        ewe.leftHerdAt = System.currentTimeMillis()
        ewe.leftHerdReason = reason
        //she is not in the list any more, so there is no card to show
        model.dbUpdateCowDetails(ewe, LEFT_HERD_TYPE, said(R.string.leave_herd_saved) { if (card.isAdded) card.dismissAllowingStateLoss() })
    }

    private fun said(savedRes: Int, onSaved: () -> Unit = {}) = object : CowRepositoryCB {
        private val context = activity.applicationContext
        override fun onRequestResult(result: Int) {
            Toast.makeText(context, if (result == 1) savedRes else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
            if (result == 1) onSaved()
        }
    }

    private fun stagesOf(animal: Cow): List<Int> = when {
        animal is Mom -> FEMALE_STAGES
        CowLabels.genderIndex(animal.gender) == 0 -> MALE_STAGES
        CowLabels.genderIndex(animal.gender) == 1 -> FEMALE_STAGES
        else -> (FEMALE_STAGES + MALE_STAGES).distinct()
    }

    private companion object {
        val FEMALE_STAGES = listOf(CowLabels.TYPE_CALF, CowLabels.TYPE_HEIFER, CowLabels.TYPE_FIRST_COW, CowLabels.TYPE_COW)
        val MALE_STAGES = listOf(CowLabels.TYPE_CALF, CowLabels.TYPE_BREEDING_CALF, CowLabels.TYPE_BULL, CowLabels.TYPE_STEER)
    }
}
