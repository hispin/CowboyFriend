package com.israel.cowboyfriend.UI.animalform

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.DatePicker
import android.widget.EditText
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.FarmNameLabelBinder
import com.israel.cowboyfriend.UI.widget.NumberField
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.getStringFromCalendar
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.interfaces.CowStorageRespose
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import de.hdodenhof.circleimageview.CircleImageView
import java.util.Calendar

/**
 * The form that the screen of the calving and the screen of the added animal share, as a window that covers the whole screen (it is opened from the
 * list of the cows and goes back to it). it holds what is the same in both: the date, the photo, the number, the gender, the ear tag, the comments, the
 * place, the voice, the save with its loading and its message, and the save itself (the picture first, then the animal). what only one of the screens
 * has is added by it through [addSections] (three slots of the layout) and put into the animal by [createCow].
 */
abstract class AnimalFormDialogFragment : DialogFragment() {

    //what the shared part of the form holds, given to [createCow]
    class Common(
        val number: Int?,
        //the gender as it is saved (in Hebrew, whatever the language of the app is)
        val gender: String,
        val comment: String,
        val earTag: Boolean,
        val latitude: Double?,
        val longitude: Double?,
        //the day on the plaque, with the time of day of now: the birth date of the animal; null when the screen starts without one and none was chosen
        val dateMillis: Long?
    )

    protected var viewModel: MyViewModelSupbase? = null
    protected val photo = PhotoField(this)
    protected val location = LocationField(this)
    protected val voice = VoiceController(this) { genderSpinner }
    protected var feedback: SaveFeedback? = null
        private set

    private var genderSpinner: Spinner? = null
    private var etNumber: EditText? = null
    private var etComments: EditText? = null
    private var cbEarTag: CheckBox? = null
    private var tvDate: TextView? = null
    private var farmName: FarmNameLabelBinder? = null
    private val handler = Handler(Looper.getMainLooper())

    //the day shown on the date plaque (today until another one is chosen)
    private var selectedDate: Calendar = Calendar.getInstance()
    //true after a day was chosen (the date window, or [setBirthDate]); a screen that starts without a birth date shows "unknown" until then
    private var dateChosen = false

    /** true when the plaque starts on today (a calf is born today); false for a screen whose animal has an unknown birth date until one is chosen */
    protected open val birthDateStartsAsToday: Boolean = true

    /** true when the animal is not saved without a number (an added animal; a calf of a calving may not have one yet) */
    protected open val numberIsRequired: Boolean = false

    /** a birth date was chosen in the date window (or the "today" button): the screen may update what depends on it */
    protected open fun onBirthDateChosen() {}

    /** the last question before the save, for a screen that has one; [save] goes on with it */
    protected open fun beforeSave(save: () -> Unit) = save()

    /** puts what only this screen has into the three slots of the form (each slot is empty when it is given) */
    protected abstract fun addSections(inflater: LayoutInflater, top: ViewGroup, afterPhoto: ViewGroup, afterGender: ViewGroup)

    /** makes the animal to save from the shared part of the form and what the screen added; null when it cannot be saved (the screen told the user why) */
    protected abstract fun createCow(imagePath: String?, common: Common): Cow?

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voice.start()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_animal_form, container, false)
        viewModel = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        feedback = SaveFeedback(view)
        genderSpinner = view.findViewById(R.id.spGenderCalf)
        etNumber = view.findViewById(R.id.etNumberOfCalf)
        etComments = view.findViewById(R.id.etComments)
        cbEarTag = view.findViewById(R.id.cbEarTag)
        tvDate = view.findViewById(R.id.tvDate)

        //the gender: the list with the bold text of the other lists of the app
        val genders = resources.getStringArray(R.array.gender_options).toList()
        val genderAdapter = ArrayAdapter(requireActivity(), R.layout.item_spinner_mom, genders)
        genderAdapter.setDropDownViewResource(R.layout.item_spinner_mom)
        genderSpinner?.adapter = genderAdapter

        //the field shows and edits the hidden field of the number (the voice writes to the field)
        bindNumberField(view.findViewById(R.id.odoNumberOfCalf), etNumber)

        //after the keyboard opened, the comments and a bit below them stay in view
        etComments?.setOnFocusChangeListener { field, hasFocus ->
            if (hasFocus) field.postDelayed({ field.requestRectangleOnScreen(android.graphics.Rect(0, 0, field.width, field.height + 200), false) }, 350)
        }

        //the camera button and, beside it, the button of choosing the picture from the gallery
        photo.bind(view.findViewById(R.id.ivTakePicture), view.findViewById(R.id.ciTakePicture), view.findViewById(R.id.btnPickPicture), view.findViewById(R.id.tvNoPhoto))
        location.bind(view.findViewById(R.id.btnSaveLocation), view.findViewById(R.id.ivLocationStatus), view.findViewById(R.id.tvLocationStatus))

        //the voice buttons: the app asks, then it listens
        view.findViewById<CircleImageView>(R.id.ciNumberOfCalf).setOnClickListener {
            //said until "end", then read back and confirmed by voice
            voice.askAnimalNumber(getString(R.string.voice_prompt_cow_number), etNumber)
        }
        view.findViewById<CircleImageView>(R.id.ciGenderOfCalf).setOnClickListener { voice.askGender(getString(R.string.voice_prompt_cow_gender)) }
        view.findViewById<CircleImageView>(R.id.ciComments).setOnClickListener {
            voice.askText(getString(R.string.voice_prompt_comment), etComments)
        }

        //the plaque shows today; a tap opens the date window (the birth date of the animal)
        showSelectedDate()
        tvDate?.setOnClickListener { showDatePicker() }

        view.findViewById<View>(R.id.ibAnimalFormClose).setOnClickListener { dismiss() }
        view.findViewById<CircleImageView>(R.id.ciSave).setOnClickListener { save() }

        //the label of the ranch shows the farm name of the user
        farmName = view.findViewById<TextView>(R.id.tvBrand)?.let { label -> viewModel?.let { FarmNameLabelBinder(label, it) } }
        farmName?.bind(viewLifecycleOwner)
        farmName?.load()

        addSections(
            inflater,
            view.findViewById(R.id.llSlotTop), view.findViewById(R.id.llSlotAfterPhoto), view.findViewById(R.id.llSlotAfterGender)
        )
        return view
    }

    override fun onStart() {
        super.onStart()
        //the window covers the whole screen, and the keyboard pushes the form up instead of covering the comments
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark)))
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        location.onStart()
    }

    override fun onStop() {
        location.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        voice.release()
        feedback?.release()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    // ----- the ear tag -----

    /** the ear tag is for a calf only: it is shown for a calf and cleared and hidden for another type, so an old tick is never saved for it */
    protected fun showEarTag(show: Boolean) {
        //an app that does not use the ear tag never shows it
        val shown = show && resources.getBoolean(R.bool.has_ear_tag)
        cbEarTag?.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) cbEarTag?.isChecked = false
    }

    // ----- the date -----

    private fun showSelectedDate() {
        tvDate?.text = if (!birthDateStartsAsToday && !dateChosen) getString(R.string.birth_date_unknown)
        else getStringFromCalendar(selectedDate, "dd/MM/yy", requireActivity())
    }

    /** puts a birth date on the plaque (from an estimated age), or takes it away (null) so the plaque says "unknown" again; it is not the day of a choice in the window */
    protected fun setBirthDate(day: Calendar?) {
        dateChosen = day != null
        selectedDate = day ?: Calendar.getInstance()
        showSelectedDate()
    }

    //the chosen day with the time of day of now, in milliseconds: the birth date of the animal
    protected fun selectedDateMillis(): Long? {
        if (!birthDateStartsAsToday && !dateChosen) return null
        val now = Calendar.getInstance()
        val result = selectedDate.clone() as Calendar
        result.set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY))
        result.set(Calendar.MINUTE, now.get(Calendar.MINUTE))
        result.set(Calendar.SECOND, now.get(Calendar.SECOND))
        return result.timeInMillis
    }

    //the date window of the birth date: another day than today, never in the future; the "today" button goes back to today
    private fun showDatePicker() {
        showDateWindow(R.string.date_dialog_title, selectedDate, allowFuture = false, showToday = true) { day, today ->
            selectedDate = if (today) Calendar.getInstance() else day
            dateChosen = true
            showSelectedDate()
            onBirthDateChosen()
        }
    }

    /**
     * the date window (wheels in the app colors) with the title [titleRes]: [onPicked] gets the day that was chosen, and whether it was the "today" button.
     * [allowFuture] lets the day be after today (a date that is planned); [showToday] shows the "today" button
     */
    protected fun showDateWindow(titleRes: Int, initial: Calendar, allowFuture: Boolean, showToday: Boolean, onPicked: (day: Calendar, today: Boolean) -> Unit) {
        val context = context ?: return
        val content = LayoutInflater.from(context).inflate(R.layout.dialog_date_picker, null, false)
        content.findViewById<TextView>(R.id.tvDateTitle).setText(titleRes)
        val picker = content.findViewById<DatePicker>(R.id.datePicker)
        if (!allowFuture) picker.maxDate = System.currentTimeMillis()
        picker.updateDate(initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH))
        val dialog = android.app.Dialog(context).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.94f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnDateOk).setOnClickListener {
            onPicked(Calendar.getInstance().apply { set(picker.year, picker.month, picker.dayOfMonth) }, false)
            dialog.dismiss()
        }
        val todayButton = content.findViewById<View>(R.id.btnDateToday)
        if (showToday) {
            todayButton.setOnClickListener {
                onPicked(Calendar.getInstance(), true)
                dialog.dismiss()
            }
        } else {
            todayButton.visibility = View.GONE
        }
        content.findViewById<View>(R.id.btnDateCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // ----- the field -----

    /** the field shows and edits the value of a hidden field (the voice writes to the field), and the field follows the field */
    protected fun bindNumberField(field: NumberField?, holder: EditText?) {
        field?.onNumberChanged = { holder?.setText(it.toString()) }
        holder?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                field?.setNumber(s?.toString()?.toIntOrNull())
            }
        })
    }

    // ----- the save -----

    protected fun hasNumber(): Boolean = (etNumber?.text?.toString()?.toIntOrNull() ?: 0) > 0

    //the picture is not a must (a quiet note above the button says when there is none). a picture that was taken is copied to the app first, and
    //then the animal is saved
    private fun save() {
        val picture = photo.photo
        val progress = feedback ?: return
        if (numberIsRequired && !hasNumber()) {
            showMissing(progress, R.string.number_required, R.id.odoNumberOfCalf)
            return
        }
        //the gender is a must for every new animal (position 0 of the list is "choose")
        if ((genderSpinner?.selectedItemPosition ?: 0) <= 0) {
            showMissing(progress, R.string.gender_required, R.id.spGenderCalf)
            return
        }
        beforeSave {
            progress.showLoading()
            //a short delay so the loading overlay is drawn before the save blocks the screen
            handler.postDelayed({
                if (picture == null) insert(null)
                else if (viewModel != null) com.israel.cowboyfriend.viewmodel.CowImageFiles.upload(picture, requireContext(), object : CowStorageRespose {
                    //the picture is on the phone (a path of a file): it is sent to the storage together with the animal when there is a network
                    override fun onRequestResult(url: String) = insert(url)

                    override fun onError() {
                        if (!isAdded) return
                        progress.hideLoading()
                        progress.showMessage(false, R.string.cow_save_failed)
                    }
                })
            }, 500)
        }
    }

    //something that is a must is missing, so nothing is saved: a message, and the field is brought into view and shaken
    private fun showMissing(progress: SaveFeedback, message: Int, fieldId: Int) {
        progress.showMessage(false, message)
        view?.findViewById<View>(fieldId)?.let { field ->
            field.requestRectangleOnScreen(android.graphics.Rect(0, 0, field.width, field.height), false)
            progress.shake(field)
        }
    }

    private fun sendPlace(cow: Cow) {
        if (cow.pastureId == null && cow.groupId == null) return
        val db = com.israel.cowboyfriend.offline.OfflineHub.db
        if (cow.pastureId != null) com.israel.cowboyfriend.offline.CowPasture.enqueue(db, cow)
        if (cow.groupId != null) com.israel.cowboyfriend.offline.CowGroupLink.enqueue(db, cow)
        com.israel.cowboyfriend.offline.OfflineHub.requestSync()
    }

    private fun insert(imagePath: String?) {
        if (!isAdded) return
        val progress = feedback ?: return
        val genderIndex = genderSpinner?.selectedItemPosition ?: 0
        val common = Common(
            //a number that was erased is 0 in the field: in an app with unmarked animals it is no number
            number = etNumber?.text.toString().toIntOrNull()?.takeIf { it > 0 || !com.israel.cowboyfriend.UI.Unmarked.isOn(requireContext()) },
            gender = CowLabels.storedGenderFromSpinner(genderIndex),
            comment = etComments?.text.toString(),
            earTag = cbEarTag?.visibility == View.VISIBLE && cbEarTag?.isChecked == true,
            latitude = location.latitude,
            longitude = location.longitude,
            dateMillis = selectedDateMillis()
        )
        val cow = createCow(imagePath, common)
        if (cow == null) {
            progress.hideLoading()
            return
        }
        viewModel?.dbInsertCowDetails(cow, object : CowRepositoryCB {
            override fun onRequestResult(result: Int) {
                //the grazing area and the group of the new animal are sent after it, as changes of their own (also when the window was closed meanwhile)
                if (result == 1) sendPlace(cow)
                if (!isAdded) return
                //the insert finished: the loading stops
                progress.hideLoading()
                if (result != 1) {
                    //the failure is shown and the form stays as it was filled, for another try
                    progress.showMessage(false, R.string.cow_save_failed)
                    return
                }
                //the animal was saved: a short message that stays after the window, and the window closes
                Toast.makeText(requireContext(), if (imagePath == null) R.string.cow_saved_no_photo else R.string.cow_saved, Toast.LENGTH_SHORT).show()
                dismissAllowingStateLoss()
            }
        })
    }
}
