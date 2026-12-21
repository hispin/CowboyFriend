package com.israel.cowboyfriend.UI.ewe

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.PregnancyEvents
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.global.BreedList
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.TYPE_COW
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.viewmodel.AnimalDetails
import com.israel.cowboyfriend.viewmodel.MotherNames
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The basic details of an animal, opened from the pencil at the top of its card: the number, the sex, the birth date, the breed, the ear tag (of a lamb), the group
 * and the grazing area, a new place for the map, and (in red) the delete. "seen" and "with its mother" are in the list, and what happened to the animal is fixed
 * in the card by opening its row
 */
class EweDetailsDialogFragment : EweFormDialogFragment() {

    private var born: Long? = null
    //the place in the list of the breeds; the name of "other" is in its field
    private var breed = 0
    private val breeds by lazy { BreedList(resources.getStringArray(R.array.breed_names).toList(), resources.getStringArray(R.array.breed_stored).toList()) }
    //0 a male, 1 a female, -1 when it is not known
    private var sex = -1
    private var marked = false
    private var rows: EwePlaceRows? = null
    private val place = EwePlaceField(this)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_ewe_details, container, false)
        bindHeader(view, getString(R.string.details_title))
        val animal = animal() ?: return view
        born = animal.created_at
        breed = breeds.placeOf(animal.breed)
        sex = CowLabels.genderIndex(animal.gender)
        marked = animal.isMarkedTag == true
        savedInstanceState?.let {
            born = it.getLong(STATE_BORN).takeIf { day -> day != 0L }
            breed = it.getInt(STATE_BREED)
            sex = it.getInt(STATE_SEX)
            marked = it.getBoolean(STATE_MARKED)
        }
        if (savedInstanceState == null) {
            view.findViewById<EditText>(R.id.etDetailsNumber).setText(animal.number?.toString())
            view.findViewById<EditText>(R.id.etDetailsGovernment).setText(animal.electronicTag)
            view.findViewById<EditText>(R.id.etDetailsBreedOther).setText(breeds.typedOf(animal.breed))
        }
        bindLambings(view, animal, savedInstanceState == null)
        bindSex(view, animal)
        bindBorn(view, animal)
        bindBreed(view)
        view.findViewById<View>(R.id.llDetailsTag).visibility = if (animal is Calf) View.VISIBLE else View.GONE
        choice(view.findViewById(R.id.llDetailsTagChoice), listOf(getString(R.string.details_tag_yes), getString(R.string.details_tag_no)), if (marked) 0 else 1) { marked = it == 0 }
        rows = EwePlaceRows(requireActivity(), model(), view, animal).also { it.bind(savedInstanceState) }
        //the place is searched only with a tap: fixing a number at home must not move the animal on the map
        place.bind(view, savedInstanceState)
        view.findViewById<View>(R.id.btnDetailsSave).setOnClickListener { save(view) }
        view.findViewById<View>(R.id.btnDetailsDelete).apply {
            //the server lets only an owner and a coordinator delete
            visibility = if (model().records.canDelete()) View.VISIBLE else View.GONE
            setOnClickListener { animal()?.let { askDelete(it) } }
        }
        return view
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_BORN, born ?: 0L)
        outState.putInt(STATE_BREED, breed)
        outState.putInt(STATE_SEX, sex)
        outState.putBoolean(STATE_MARKED, marked)
        rows?.save(outState)
        place.save(outState)
    }

    override fun onDestroyView() {
        rows = null
        place.stop()
        super.onDestroyView()
    }

    // ----- the fields -----

    //a ewe that lambed, or is pregnant, is a female: a change would lose her lambings
    private fun isSexKnownForSure(animal: Cow): Boolean =
        animal is Mom && (animal.calvings.isNotEmpty() || (animal.num_of_calvings ?: 0) > 0 || PregnancyEvents.isPregnant(animal))

    private fun bindSex(view: View, animal: Cow) {
        val fixed = isSexKnownForSure(animal)
        view.findViewById<View>(R.id.llDetailsSex).visibility = if (fixed) View.GONE else View.VISIBLE
        view.findViewById<View>(R.id.tvDetailsSexFixed).visibility = if (fixed) View.VISIBLE else View.GONE
        choice(view.findViewById(R.id.llDetailsSex), listOf(getString(R.string.details_male), getString(R.string.details_female)), sex) { sex = it }
    }

    //the lambings that are counted and have no record, of a ewe: the only place that corrects them
    private fun bindLambings(view: View, animal: Cow, first: Boolean) {
        //the field is in the row of the breed, and its explanation under that row
        for (id in listOf(R.id.llDetailsLambings, R.id.tvDetailsLambingsHint)) view.findViewById<View>(id).visibility = if (animal is Mom) View.VISIBLE else View.GONE
        if (first && animal is Mom) view.findViewById<EditText>(R.id.etDetailsLambings).setText(animal.calvingsWithoutRecord().toString())
    }

    private fun lambingsBefore(animal: Cow): Int? =
        if (animal is Mom) view?.findViewById<EditText>(R.id.etDetailsLambings)?.text?.toString()?.let { it.trim().toIntOrNull() ?: 0 } else null

    private fun bindBorn(view: View, animal: Cow) {
        val line = view.findViewById<TextView>(R.id.tvDetailsBorn)
        val draw = { line.text = born?.let { SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(it)) } ?: getString(R.string.details_born_unknown) }
        draw()
        //the lambing in the card of the mother has a day of its own
        val ofLambing = LambCard.lambing(animal, MotherNames.momOf(animal, model().cowsDetails.orEmpty()) as? Mom) != null
        line.setOnClickListener {
            hideKeyboard()
            val dialogs = CowEventDialogs(requireActivity(), model())
            dialogs.pickDate(R.string.details_born, born ?: System.currentTimeMillis(), allowPast = true, allowFuture = false, allowToday = true) {
                born = dialogs.dayToMillis(it)
                draw()
                view.findViewById<View>(R.id.tvDetailsBornHint).visibility = if (ofLambing) View.VISIBLE else View.GONE
            }
        }
    }

    private fun bindBreed(view: View) {
        val line = view.findViewById<TextView>(R.id.tvDetailsBreed)
        val draw = {
            line.text = breeds.names[breed]
            view.findViewById<View>(R.id.llDetailsBreedOther).visibility = if (breed == breeds.other) View.VISIBLE else View.GONE
        }
        draw()
        line.setOnClickListener {
            hideKeyboard()
            EwePicker.show(requireActivity(), model(), getString(R.string.add_breed_label), breeds.names.mapIndexed { index, name ->
                EwePicker.Row(name) {
                    breed = index
                    draw()
                }
            })
        }
    }

    // ----- the save -----

    private fun save(view: View) {
        hideKeyboard()
        val animal = animal() ?: return say(R.string.history_save_failed)
        val typed = view.findViewById<EditText>(R.id.etDetailsNumber).text.toString().trim().toIntOrNull()?.takeIf { it > 0 }
        //a number can be fixed but not taken away
        if (typed == null && animal.number != null) return say(R.string.details_number_missing)
        val twin = twinOf(animal, typed)
        if (twin == null) {
            saveNow(animal, typed)
            return
        }
        EwePicker.ask(
            requireActivity(), model(), getString(R.string.details_twice_title), getString(R.string.details_twice_message, EweName.title(requireContext(), twin)),
            getString(R.string.details_twice_yes), serious = false
        ) { if (isAdded) animal()?.let { saveNow(it, typed) } }
    }

    //another living animal with the same number and the same year of birth: the two could not be told apart. only when the number or the birth was changed here
    private fun twinOf(animal: Cow, number: Int?): Cow? {
        if (number == null || (number == animal.number && born == animal.created_at)) return null
        val label = CowLabels.momLabel(number, born)
        return model().cowsDetails.orEmpty().firstOrNull { it.id != animal.id && !it.isCorpse && CowLabels.momLabel(it.number, it.created_at) == label }
    }

    private fun saveNow(animal: Cow, number: Int?) {
        val was = animal.created_at
        val newSex = sex != CowLabels.genderIndex(animal.gender)
        val details = AnimalDetails.of(animal).copy(
            number = number, breed = breeds.toSave(breed, view?.findViewById<EditText>(R.id.etDetailsBreedOther)?.text?.toString()), bornAt = born,
            gender = if (newSex) CowLabels.storedGenderFromSpinner(sex + 1) else animal.gender,
            markedTag = if (animal is Calf && marked != (animal.isMarkedTag == true)) marked else animal.isMarkedTag,
            place = place.value, calvingsBefore = if (newSex) null else lambingsBefore(animal),
            governmentNumber = view?.findViewById<EditText>(R.id.etDetailsGovernment)?.text?.toString()
        )
        if (newSex) moveStage(animal)
        //another stage is a new object in the list
        val now = animal() ?: return say(R.string.history_save_failed)
        if (!model().records.saveDetails(now, details, model().cowsDetails.orEmpty())) return say(R.string.history_save_failed)
        //the birth weight was weighed on the day of the birth, so it moves with it
        val bornNow = born
        if (bornNow != null && bornNow != was) now.weighings.filter { it.kind == WeighingKind.BIRTH }.forEach {
            model().weighings.update(eweId, it, it.weightKg, bornNow, WeighingKind.BIRTH)
        }
        rows?.applyTo(now)
        say(R.string.details_saved)
        model().tours.dbLoadTourState()
        dismiss()
    }

    //a grown animal whose sex was wrong is moved to the same stage of the other sex (a lamb is a lamb)
    private fun moveStage(animal: Cow) {
        val type = STAGE_OF_OTHER_SEX[CowLabels.typeIndex(animal.cowType)] ?: return
        if (CowLabels.isMale(type) != (sex == 0)) return
        CowLabels.storedType(type)?.let { model().dbUpdateCowDetails(animal.convertTo(it), TYPE_COW) }
    }

    private fun say(text: Int) = Toast.makeText(requireContext(), text, Toast.LENGTH_SHORT).show()

    // ----- the delete -----

    private fun askDelete(animal: Cow) = EwePicker.ask(
        requireActivity(), model(), getString(R.string.delete_cow_confirm_title), getString(R.string.details_delete_message, EweName.title(requireContext(), animal)),
        getString(R.string.delete_cow_confirm_yes), serious = true
    ) {
        val context = requireActivity().applicationContext
        //the card closes by itself: the animal is not in the list any more
        model().dbDeleteCow(animal, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) =
                Toast.makeText(context, if (result == 1) R.string.delete_cow_done else R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
        })
        if (isAdded) dismissAllowingStateLoss()
    }

    private companion object {
        const val STATE_BORN = "born"
        const val STATE_BREED = "breed"
        const val STATE_SEX = "sex"
        const val STATE_MARKED = "marked"

        val STAGE_OF_OTHER_SEX = mapOf(
            CowLabels.TYPE_HEIFER to CowLabels.TYPE_BREEDING_CALF, CowLabels.TYPE_BREEDING_CALF to CowLabels.TYPE_HEIFER,
            CowLabels.TYPE_FIRST_COW to CowLabels.TYPE_BULL, CowLabels.TYPE_COW to CowLabels.TYPE_BULL,
            CowLabels.TYPE_BULL to CowLabels.TYPE_COW, CowLabels.TYPE_STEER to CowLabels.TYPE_COW
        )
    }
}
