package com.israel.cowboyfriend.UI.animalform

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.groups.PlacePicker
import com.israel.cowboyfriend.UI.widget.CowTypeCarouselView
import com.israel.cowboyfriend.UI.widget.NumberField
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Event
import com.israel.cowboyfriend.classes.HealthIssues
import com.israel.cowboyfriend.classes.MedicalProblem
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Origin
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.classes.PurchaseInfo
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.getStringFromCalendar
import de.hdodenhof.circleimageview.CircleImageView
import java.util.Calendar

/**
 * The screen of the added animal: an animal that came to the herd and was not born in it (a cow that was bought, or one that was in the herd before the
 * app). it asks for what screen 2 of the list of fields for Ofer asks: the type (a first-cow, a cow, a bull or a calf), the number, the gender, the photo,
 * where it came from (born in the herd / bought), the birth date or an estimated age, from whom and when and for how much it was bought, the calvings it
 * had before (for a first-cow and a cow), its present state (pregnant / empty), the group and the grazing area, the electronic tag and the known health
 * problems.
 * the type starts as a cow. a calf that is added here has no mother in the herd, so no calving is recorded for it (a calf that was born is added by the
 * screen of the calving). the birth date starts as "unknown" (an animal that was bought is rarely known to the day). the rest of the form is
 * [AnimalFormDialogFragment].
 */
class AddAnimalDialogFragment : AnimalFormDialogFragment() {

    private var typeCarousel: CowTypeCarouselView? = null
    private var calvingsBlock: View? = null
    private var etCalvings: EditText? = null
    private var types: List<String> = emptyList()

    //where it came from: null while it is not chosen (not known)
    private var origin: Origin? = null
    private var originChips: ViewGroup? = null
    private var purchaseBlock: View? = null
    private var etSeller: EditText? = null
    private var etPrice: EditText? = null
    private var tvPurchaseDate: TextView? = null
    private var btnPurchaseDateClear: View? = null
    private var purchaseDate: Long? = null

    //the estimated age in years: null while it is not known (the plaque then shows the birth date that was chosen, or "unknown")
    private var ageYears: Int? = null
    private var tvAge: TextView? = null

    //the present state: null (nothing chosen), or pregnant, or empty
    private var statePregnant = false
    private var stateEmpty = false
    private var stateBlock: View? = null
    private var stateChips: ViewGroup? = null

    private var etElectronicTag: EditText? = null

    //the breed: only when the app has a list of breeds (breed_names, the sheep app); the cattle app has an empty list and no field
    private var breed: BreedField? = null

    //the group and the grazing area that are chosen
    private var place: PlacePicker? = null

    //the health problems that are known: the chosen codes of [HealthIssues] (and OTHER_CODE with its text)
    private val healthSelected = LinkedHashSet<String>()
    private var healthChips: ViewGroup? = null
    private var etHealthOther: EditText? = null

    //the birth date is unknown until a day or an age is chosen
    override val birthDateStartsAsToday: Boolean get() = false

    //a day that was chosen in the date window replaces an estimated age
    override fun onBirthDateChosen() {
        ageYears = null
        showAge()
    }

    override fun addSections(inflater: LayoutInflater, top: ViewGroup, afterPhoto: ViewGroup, afterGender: ViewGroup) {
        afterPhoto.addView(inflater.inflate(R.layout.section_add_type, afterPhoto, false))
        //right after the gender
        breed = BreedField.bind(afterGender)
        afterGender.addView(inflater.inflate(R.layout.section_pasture, afterGender, false))
        afterGender.addView(inflater.inflate(R.layout.section_add_origin, afterGender, false))
        afterGender.addView(inflater.inflate(R.layout.section_add_calvings, afterGender, false))
        afterGender.addView(inflater.inflate(R.layout.section_add_state, afterGender, false))
        typeCarousel = afterPhoto.findViewById(R.id.spNewCowType)
        calvingsBlock = afterGender.findViewById(R.id.llAddCalvings)
        etCalvings = afterGender.findViewById(R.id.etNumberOfCalvings)
        bindNumberField(afterGender.findViewById<NumberField>(R.id.odoNumberOfCalvings), etCalvings)
        afterGender.findViewById<CircleImageView>(R.id.ciNumberOfCalvings).setOnClickListener {
            voice.askNumber(getString(R.string.voice_prompt_calvings_number), etCalvings)
        }

        bindOrigin(afterGender)
        bindAge(afterGender)
        bindPurchase(afterGender)
        bindState(afterGender)
        bindHealth(afterGender)
        etElectronicTag = afterGender.findViewById(R.id.etAddElectronicTag)
        place = viewModel?.let { PlacePicker.bind(afterGender, it) }

        //the types in the language of the app (the position is the saved type); the carousel starts on a cow
        //(the names are listed in the order that the user reads the stages, see CowLabels.DISPLAY_ORDER: the position in the carousel is not the saved type)
        val typeNames = resources.getStringArray(R.array.cow_type)
        types = CowLabels.DISPLAY_ORDER.mapNotNull { typeNames.getOrNull(it) }
        typeCarousel?.setItems(types, displayPositionOf(CowLabels.TYPE_COW))
        typeCarousel?.onSelectionChanged = { position, _ -> showFieldsOfType(CowLabels.DISPLAY_ORDER.getOrElse(position) { CowLabels.TYPE_COW }) }
        showFieldsOfType(CowLabels.TYPE_COW)
    }

    // ----- the type -----

    //the fields that follow the type: a calf has an ear tag, a first-cow and a cow have a number of calvings and a state
    private fun showFieldsOfType(typeIndex: Int) {
        showEarTag(typeIndex == CowLabels.TYPE_CALF)
        val hasCalvings = CowLabels.isFemaleBreeder(typeIndex)
        calvingsBlock?.visibility = if (hasCalvings) View.VISIBLE else View.GONE
        stateBlock?.visibility = if (hasCalvings) View.VISIBLE else View.GONE
        //a number of calvings and a state that are hidden are never saved for another type
        if (!hasCalvings) {
            etCalvings?.setText("")
            statePregnant = false
            stateEmpty = false
            showStateChips()
        }
    }

    //the position of the chosen type in the list of the current language: 0 calf, 1 first-cow, 2 cow, 3 bull
    //the saved type (the position in CowLabels) of what the carousel shows, and the place of a type in the carousel
    private fun selectedTypeIndex(): Int = CowLabels.DISPLAY_ORDER.getOrElse(types.indexOf(typeCarousel?.selectedItem)) { CowLabels.TYPE_COW }

    private fun displayPositionOf(type: Int): Int = CowLabels.DISPLAY_ORDER.indexOf(type).coerceAtLeast(0)

    // ----- the origin, the age and the purchase -----

    //a chip in the style of the health chips; [onTap] runs when it is pressed
    private fun chip(textRes: Int, onTap: () -> Unit): TextView {
        val chip = TextView(requireContext(), null, 0, R.style.Ww_HealthChip)
        chip.setText(textRes)
        chip.setOnClickListener { onTap() }
        return chip
    }

    //the two choices of the origin; a second tap on the chosen one takes the choice back (not known)
    private fun bindOrigin(root: View) {
        val group = root.findViewById<ViewGroup>(R.id.cgAddOrigin)
        originChips = group
        purchaseBlock = root.findViewById(R.id.llAddPurchase)
        group.addView(chip(R.string.add_origin_born) { chooseOrigin(Origin.BORN_IN_HERD) })
        group.addView(chip(R.string.add_origin_bought) { chooseOrigin(Origin.PURCHASED) })
    }

    private fun chooseOrigin(chosen: Origin) {
        origin = if (origin == chosen) null else chosen
        showOrigin()
    }

    //the chosen origin is rust, and the details of a purchase are shown for a bought animal only
    private fun showOrigin() {
        val group = originChips ?: return
        group.getChildAt(0)?.isSelected = origin == Origin.BORN_IN_HERD
        group.getChildAt(1)?.isSelected = origin == Origin.PURCHASED
        purchaseBlock?.visibility = if (origin == Origin.PURCHASED) View.VISIBLE else View.GONE
    }

    //the estimated age: minus and plus change the years, and the birth date on the plaque follows (today minus the years); under one year it is "unknown" again
    private fun bindAge(root: View) {
        tvAge = root.findViewById(R.id.tvAddAge)
        root.findViewById<View>(R.id.btnAddAgeMinus).setOnClickListener { changeAge(-1) }
        root.findViewById<View>(R.id.btnAddAgePlus).setOnClickListener { changeAge(+1) }
        showAge()
    }

    private fun changeAge(step: Int) {
        val now = ageYears
        val next = when {
            now == null && step > 0 -> 1
            now == null -> null
            else -> (now + step).takeIf { it in 1..MAX_AGE_YEARS } ?: if (step < 0) null else now
        }
        ageYears = next
        //the birth date of an estimate is the same day, that many years ago; without an age the plaque is "unknown" again
        setBirthDate(next?.let { years -> Calendar.getInstance().apply { add(Calendar.YEAR, -years) } })
        showAge()
    }

    private fun showAge() {
        val years = ageYears
        tvAge?.text = when (years) {
            null -> getString(R.string.birth_date_unknown)
            1 -> getString(R.string.add_age_year_one)
            else -> getString(R.string.add_age_years, years)
        }
    }

    //from whom, the day and the price of a purchase (every field is optional)
    private fun bindPurchase(root: View) {
        etSeller = root.findViewById(R.id.etAddSeller)
        etPrice = root.findViewById(R.id.etAddPrice)
        tvPurchaseDate = root.findViewById(R.id.tvAddPurchaseDate)
        btnPurchaseDateClear = root.findViewById(R.id.btnAddPurchaseDateClear)
        root.findViewById<View>(R.id.llAddPurchaseDate).setOnClickListener { askPurchaseDate() }
        btnPurchaseDateClear?.setOnClickListener {
            purchaseDate = null
            showPurchaseDate()
        }
        showPurchaseDate()
    }

    private fun askPurchaseDate() {
        val initial = Calendar.getInstance().apply { purchaseDate?.let { timeInMillis = it } }
        showDateWindow(R.string.add_purchase_date_hint, initial, allowFuture = false, showToday = true) { day, _ ->
            purchaseDate = day.timeInMillis
            showPurchaseDate()
        }
    }

    private fun showPurchaseDate() {
        val day = purchaseDate
        tvPurchaseDate?.text = if (day == null) getString(R.string.add_purchase_date_hint)
        else getStringFromCalendar(Calendar.getInstance().apply { timeInMillis = day }, "dd/MM/yy", requireActivity())
        btnPurchaseDateClear?.visibility = if (day == null) View.GONE else View.VISIBLE
    }

    // ----- the state, the health -----

    //pregnant or empty: one of them or none (a second tap takes the choice back)
    private fun bindState(root: View) {
        stateBlock = root.findViewById(R.id.llAddState)
        val group = root.findViewById<ViewGroup>(R.id.cgAddState)
        stateChips = group
        group.addView(chip(R.string.add_state_pregnant) {
            statePregnant = !statePregnant
            if (statePregnant) stateEmpty = false
            showStateChips()
        })
        group.addView(chip(R.string.add_state_empty) {
            stateEmpty = !stateEmpty
            if (stateEmpty) statePregnant = false
            showStateChips()
        })
    }

    private fun showStateChips() {
        val group = stateChips ?: return
        group.getChildAt(0)?.isSelected = statePregnant
        group.getChildAt(1)?.isSelected = stateEmpty
    }

    //the known problems: the catalog of the health problems, without the entries that belong to a pregnancy or a new calf (they are events of their own),
    //and "other" with a text
    private fun bindHealth(root: View) {
        val group = root.findViewById<ViewGroup>(R.id.cgAddHealth)
        healthChips = group
        etHealthOther = root.findViewById(R.id.etAddHealthOther)
        for (issue in HealthIssues.CATALOG.filter { it.code !in NOT_FOR_NEW_ANIMAL }) {
            val chip = TextView(requireContext(), null, 0, R.style.Ww_HealthChip)
            chip.setText(issue.labelRes)
            chip.tag = issue.code
            chip.setOnClickListener { toggleHealth(issue.code) }
            group.addView(chip)
        }
        val other = TextView(requireContext(), null, 0, R.style.Ww_HealthChip)
        other.setText(R.string.health_other)
        other.tag = HealthIssues.OTHER_CODE
        other.setOnClickListener { toggleHealth(HealthIssues.OTHER_CODE) }
        group.addView(other)
    }

    private fun toggleHealth(code: String) {
        if (!healthSelected.add(code)) healthSelected.remove(code)
        showHealth()
    }

    private fun showHealth() {
        val group = healthChips ?: return
        for (i in 0 until group.childCount) {
            val chip = group.getChildAt(i)
            chip.isSelected = chip.tag in healthSelected
        }
        val other = HealthIssues.OTHER_CODE in healthSelected
        etHealthOther?.visibility = if (other) View.VISIBLE else View.GONE
        if (!other) etHealthOther?.setText("")
    }

    // ----- the save -----

    //an added animal is not saved without its number, unless the app has unmarked animals: then it asks first
    override val numberIsRequired: Boolean get() = !com.israel.cowboyfriend.UI.Unmarked.isOn(requireContext())

    override fun beforeSave(save: () -> Unit) {
        if (hasNumber()) return save()
        com.israel.cowboyfriend.UI.groups.GroupDialogs.confirm(
            requireContext(), getString(R.string.unmarked_save_title), getString(R.string.unmarked_save_message),
            getString(R.string.unmarked_save_yes), getString(R.string.lambing_gap_no)
        ) { if (isAdded) save() }
    }

    override fun createCow(imagePath: String?, common: Common): Cow? {
        val now = System.currentTimeMillis()
        val typeIndex = selectedTypeIndex()
        val isMom = CowLabels.isFemaleBreeder(typeIndex)
        //the type is saved as the Hebrew text of its position, whatever the language of the app is
        val cowType = CowLabels.storedType(typeIndex) ?: typeCarousel?.selectedItem.toString()
        val animal = Cow.create(
            number = common.number,
            number_mom = null,
            gender = common.gender,
            image_url = imagePath,
            user_id = viewModel?.currentEmail(),
            comment = common.comment,
            latitude = common.latitude,
            longitude = common.longitude,
            location_updated_at = if (common.latitude != null && common.longitude != null) now else null,
            last_seen_at = now,
            cowType = cowType,
            with_mom = null,
            isMarkedTag = common.earTag
        )
        animal.isMarkedTag = common.earTag
        //the day on the plaque is the birth date of the animal (created_at in the table); null when it is not known
        animal.created_at = common.dateMillis
        //an age that was estimated: the birth date is a guess
        animal.birthDateEstimated = ageYears != null && common.dateMillis != null

        //where it came from, and the purchase for a bought animal (only what was filled)
        animal.origin = origin
        if (origin == Origin.PURCHASED) {
            val seller = etSeller?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val price = etPrice?.text?.toString()?.trim()?.toDoubleOrNull()
            if (seller != null || purchaseDate != null || price != null) animal.purchase = PurchaseInfo(seller, purchaseDate, price)
        }
        animal.electronicTag = etElectronicTag?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        breed?.applyTo(animal)
        animal.groupId = place?.groupId
        animal.pastureId = place?.pastureId

        //the number of calvings is saved only for a first-cow and a cow: it is also the calvings she had before she came to the herd
        if (isMom) {
            val calvings = etCalvings?.text.toString().toIntOrNull()
            (animal as? Mom)?.num_of_calvings = calvings
            (animal as? Mom)?.calvingsBeforeArrival = calvings
        }

        //the events that start with the animal: a pregnancy (the state "pregnant"), and a medical problem for every known problem
        val events = ArrayList<Event>()
        if (isMom && statePregnant) events.add(Pregnancy())
        for (code in HealthIssues.build(healthSelected, etHealthOther?.text?.toString())) events.add(MedicalProblem(healthIssueCode = code))
        animal.events = events
        return animal
    }

    companion object {
        fun newInstance() = AddAnimalDialogFragment()

        //the oldest age that the stepper reaches
        //the highest estimated age, of the species of the app (Species.kt)
        private const val MAX_AGE_YEARS = com.israel.cowboyfriend.species.Species.MAX_AGE_YEARS

        //the entries of the catalog that are not a problem of an animal that is added: a pregnancy is the state of the animal and a calving and a weak calf
        //belong to a calving
        private val NOT_FOR_NEW_ANIMAL = setOf("pregnant", "calving", "weak_calf")
    }
}
