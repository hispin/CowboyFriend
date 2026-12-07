package com.israel.cowboyfriend.UI.animalform

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.FarmNameLabelBinder
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MotherSearch
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels

/**
 * The screen of the calving: a new calf that was born to a mother. the mother is shown at the top and cannot be changed here: she is chosen before the
 * form opens (from her card she is already known, from the button of the list a window chooses her), or she is "unknown" (a calf whose mother nobody saw
 * is recorded with "unknown"). the type is always a calf, so there is no choice of a type. after a save the window closes; the second calf of a twin
 * calving is entered by opening it again for the same mother (a calf born the same day joins her calving). the rest of the form is
 * [AnimalFormDialogFragment].
 *
 * the only argument is the id of the mother, or none to ask for her first (so it survives a rotation).
 */
class CalvingDialogFragment : AnimalFormDialogFragment() {

    //the mother of the calf: null while she is not chosen yet, and when she is unknown (see [motherDecided])
    private var mother: Cow? = null
    private var motherDecided = false

    private var tvMother: TextView? = null
    private var cbWithMom: CheckBox? = null
    private var calvingDifficulty = CalvingDifficulty.NONE
    private var difficultyChips: ViewGroup? = null
    private var birthWeightField: WeightField? = null
    //the mother as a second title, in the look of the name of the ranch
    private var motherTitle: FarmNameLabelBinder? = null

    //what was decided before a rotation: the mother (her id) or "unknown" (no id)
    private var savedMotherId: Int? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        motherDecided = savedInstanceState?.getBoolean(STATE_DECIDED, false) ?: false
        savedMotherId = savedInstanceState?.takeIf { it.containsKey(STATE_MOTHER_ID) }?.getInt(STATE_MOTHER_ID)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_DECIDED, motherDecided)
        mother?.id?.let { outState.putInt(STATE_MOTHER_ID, it) }
    }

    override fun addSections(inflater: LayoutInflater, top: ViewGroup, afterPhoto: ViewGroup, afterGender: ViewGroup) {
        //the mother and the title at the top, "with the mother" and how the calving went after the gender; a calf has an ear tag
        top.addView(inflater.inflate(R.layout.section_calving_mother, top, false))
        afterGender.addView(inflater.inflate(R.layout.section_calving_details, afterGender, false))
        tvMother = top.findViewById(R.id.tvMotherValue)
        cbWithMom = afterGender.findViewById(R.id.cbWithMomNew)
        difficultyChips = afterGender.findViewById(R.id.cgCalvingDifficulty)
        birthWeightField = WeightField(afterGender, voice)
        motherTitle = viewModel?.let { model -> tvMother?.let { FarmNameLabelBinder(it, model) } }
        showEarTag(true)
        buildDifficultyChips()
        showMotherLine(null, decided = false)
    }

    //the mother: from the argument (or from before a rotation); with no argument the window that chooses her opens
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val id = arguments?.getInt(ARG_MOTHER_ID, NO_MOTHER) ?: NO_MOTHER
        when {
            motherDecided -> setMother(savedMotherId?.let { findAnimal(it) })
            id != NO_MOTHER -> {
                val found = findAnimal(id)
                if (found == null) {
                    Toast.makeText(requireContext(), R.string.calving_mother_missing, Toast.LENGTH_LONG).show()
                    view.post { dismissAllowingStateLoss() }
                } else {
                    setMother(found)
                }
            }
            else -> view.post { askForMother() }
        }
    }

    private fun findAnimal(id: Int): Cow? = viewModel?.cowsDetails?.firstOrNull { it.id == id }

    //the window that chooses the mother: "unknown" or one of the living mothers. closing it without a choice closes the screen too
    private fun askForMother() {
        if (!isAdded) return
        val mothers = MotherSearch.mothers(viewModel?.cowsDetails.orEmpty())
        MotherPickerDialog(
            fragment = this,
            mothers = mothers,
            voice = voice,
            onPicked = { chosen -> onMotherPicked(chosen) },
            onCancel = { if (!motherDecided) dismissAllowingStateLoss() }
        ).show()
    }

    //a mother was picked from the button of the list: the result of the calving is asked first (a live calf opens this screen again with her,
    //a calf born dead and an abortion are recorded without a calf, see CowEventDialogs). "unknown" is a live calf, so the screen stays
    private fun onMotherPicked(chosen: Cow?) {
        val model = viewModel
        val host = activity
        if (chosen == null || model == null || host == null) {
            setMother(chosen)
            return
        }
        dismissAllowingStateLoss()
        com.israel.cowboyfriend.UI.events.CowEventDialogs(host, model).showCalvingChoice(chosen)
    }

    //the mother is decided (a cow, or null for unknown): she is shown, and "with the mother" is for a known mother only
    private fun setMother(chosen: Cow?) {
        mother = chosen
        motherDecided = true
        showMotherLine(chosen, decided = true)
        cbWithMom?.visibility = if (chosen != null) View.VISIBLE else View.GONE
        if (chosen == null) cbWithMom?.isChecked = false
    }

    //the title of the mother: "mom 12 ’24" (her number and the year of her birth) or "mom: unknown"; hidden while she is not chosen yet
    private fun showMotherLine(chosen: Cow?, decided: Boolean) {
        val line = tvMother ?: return
        line.visibility = if (decided) View.VISIBLE else View.GONE
        if (!decided) return
        val text: CharSequence = if (chosen != null) {
            val label = CowLabels.momLabelForScreen(CowLabels.momLabel(chosen.number, chosen.created_at) ?: chosen.number?.toString() ?: "-")
            CowLabels.styleMomYear(getString(R.string.card_mom, label), ContextCompat.getColor(requireContext(), R.color.ww_saddle))
        } else {
            getString(R.string.card_mom_unknown)
        }
        motherTitle?.show(text)
    }

    //one chip for every level of the difficulty of the calving; the chosen one is rust
    private fun buildDifficultyChips() {
        val group = difficultyChips ?: return
        group.removeAllViews()
        CalvingDifficulty.LABELS.forEachIndexed { level, labelRes ->
            val chip = TextView(requireContext(), null, 0, R.style.Ww_HealthChip)
            chip.setText(labelRes)
            chip.isSelected = level == calvingDifficulty
            chip.setOnClickListener {
                calvingDifficulty = level
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == level
            }
            group.addView(chip)
        }
    }

    override fun createCow(imagePath: String?, common: Common): Cow? {
        //the birth weight is not a must: nothing (or 0 on the odometer) is no weighing
        val birthWeight = Weighings.parseKg(birthWeightField?.text)
        val now = System.currentTimeMillis()
        val withMom: Long? = if (mother != null && cbWithMom?.isChecked == true) now else null
        val calf = Cow.create(
            number = common.number,
            number_mom = mother?.number,
            gender = common.gender,
            image_url = imagePath,
            user_id = viewModel?.currentEmail(),
            comment = common.comment,
            latitude = common.latitude,
            longitude = common.longitude,
            location_updated_at = if (common.latitude != null && common.longitude != null) now else null,
            last_seen_at = now,
            //a calving gives a calf: the type is saved as the Hebrew text of the calf, whatever the language of the app is
            cowType = CowLabels.storedType(CowLabels.TYPE_CALF),
            with_mom = withMom,
            isMarkedTag = common.earTag
        )
        calf.isMarkedTag = common.earTag
        //the day on the plaque is the birth date of the calf (created_at in the table)
        calf.created_at = common.dateMillis ?: now
        //the exact mother that was chosen (the number alone can belong to cows of other years); a calf of an unknown mother has none
        calf.momId = mother?.id
        //a calf is born in the group and the grazing area of its mother (they can be changed later in the edit window)
        calf.groupId = mother?.groupId
        calf.pastureId = mother?.pastureId
        if (mother != null) (calf as? Calf)?.calvingDifficulty = calvingDifficulty
        //the birth weight is the first weighing of the calf, on the day of its birth
        if (birthWeight != null) calf.weighings = listOf(Weighing(weighedAt = calf.created_at ?: now, weightKg = birthWeight, kind = WeighingKind.BIRTH))
        return calf
    }

    companion object {
        private const val ARG_MOTHER_ID = "motherId"
        private const val NO_MOTHER = -1
        private const val STATE_DECIDED = "motherDecided"
        private const val STATE_MOTHER_ID = "motherId"

        /** the screen for a calf of the mother with this id (a number that is not a mother of the list closes it), or for a mother that is chosen first */
        fun newInstance(motherId: Int? = null) = CalvingDialogFragment().apply {
            arguments = Bundle().apply { putInt(ARG_MOTHER_ID, motherId ?: NO_MOTHER) }
        }
    }
}
