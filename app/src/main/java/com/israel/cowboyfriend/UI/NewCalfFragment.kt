package com.israel.cowboyfriend.UI

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.helper.FarmNameLabelBinder
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CowDetails
import com.israel.cowboyfriend.global.AppLanguage
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.PhotoCapture
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LATITUDE
import com.israel.cowboyfriend.global.CURRENT_LOCATION_LONGITUDE
import com.israel.cowboyfriend.global.GET_CURRENT_SINGLE_LOCATION_KEY
import com.israel.cowboyfriend.global.UIHelper
import com.israel.cowboyfriend.global.baseUrl
import com.israel.cowboyfriend.global.getStringFromCalendar
import com.israel.cowboyfriend.interfaces.CowRepositoryCB
import com.israel.cowboyfriend.interfaces.CowStorageRespose
import com.israel.cowboyfriend.services.ServiceFindSingleLocation
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import dagger.hilt.android.AndroidEntryPoint
import de.hdodenhof.circleimageview.CircleImageView
import io.github.jan.supabase.auth.auth
import java.util.Calendar
import java.util.Locale

@AndroidEntryPoint
class NewCalfFragment : Fragment() , TextToSpeech.OnInitListener{

    //private var startCamera: ActivityResultLauncher<Intent>?=null
    private var myTextOrder: String?=null
    //the picture of the new cow: a picture is a must to save the cow, and it counts only after the camera took it
    private val photoCapture = PhotoCapture<Uri>()
    private var textToSpeech:TextToSpeech?=null
    private var etCurrent:EditText? = null
    private var hasToBeNumber:Boolean = false
    private var etNumberOfCalf:EditText? = null
    private var ciNumberOfCalf:CircleImageView?=null
    private var spGenderCalf:Spinner? = null
    private var ciGenderOfCalf:CircleImageView?=null
    //private var etNumberOfMom:EditText? = null
    private var ciNumberOfMom:CircleImageView?=null
    private var ciTakePicture:CircleImageView?=null
    private var ivTakePicture:ImageView?=null
    private var tvDate:TextView?=null
    private var ciSave: CircleImageView?=null
    private var myViewModelSupbase: MyViewModelSupbase? = null
    private var etComments: EditText?=null
    private var ciComments: CircleImageView?=null
    //fixed saving overlay (spinning horseshoe) and the result banner shown after a save
    private var loadingOverlay: View?=null
    private var ivLoadingSpinner: ImageView?=null
    private var resultBanner: View?=null
    private var ivResultIcon: ImageView?=null
    private var tvResultText: TextView?=null
    //hides the result banner by itself after RESULT_BANNER_MILLIS
    private val resultHandler = Handler(Looper.getMainLooper())
    private val hideResultRunnable = Runnable { hideResult() }
    private var tvLocationLatitude: TextView?=null
    private var tvLocationLongitude: TextView?=null
    private var btnSaveLocation: Button?=null
    //status icon + text next to the save location button (location captured / not captured)
    private var ivLocationStatus: android.widget.ImageView?=null
    private var tvLocationStatus: TextView?=null
    private var spNewCowType: com.israel.cowboyfriend.UI.widget.CowTypeCarouselView?=null
    private var cbWithMomNew: CheckBox?=null
    private var cbEarTag: CheckBox?=null
    private var tvNumberOfMom: TextView?=null
    private var tvNumberOfCalvings: TextView?=null
    private var tvComments: TextView?=null
    private var etNumberOfCalvings: EditText?=null
    private var tvBrand : TextView?=null
    //binds the label above to the farm name of the logged in user
    private var farmNameBinder: FarmNameLabelBinder? = null
    //2-digit odometer that shows / edits the hidden etNumberOfCalvings
    private var odoNumberOfCalvings: com.israel.cowboyfriend.UI.widget.OdometerNumberView?=null
    private var ciNumberOfCalvings: CircleImageView?=null
    private var cowTypeArray: Array<out String?>?=null
    private var spMoms: Spinner? = null
    //the small "?" next to the title of the mother (the guide of choosing her by voice)
    private var btnMomGuide: View? = null
    //how the calving went: the title, the chips (one for every CalvingDifficulty) and the chosen level
    private var tvCalvingDifficulty: View? = null
    private var cgCalvingDifficulty: android.view.ViewGroup? = null
    private var calvingDifficulty = CalvingDifficulty.NONE
    //the cows of the mother list, in the order of its items (the first item of the list is the placeholder, not a cow)
    private var momCows: List<CowDetails> = emptyList()
    //how long the save result banner stays on screen
    private val RESULT_BANNER_MILLIS = 3200L
    private var isMomNumberField = false
    private var isGenderField = false
    private val UTTERANCE_ID = "my_unique_utterance_id"
    private val UTTERANCE_ID_MESSAGE = "my_message_utterance_id"

    /**
     *  callback function that is called when the Text-to-Speech (TTS) engine has finished its initialization process
     */
    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            //the voice speaks in the language chosen in the app
            val result = textToSpeech?.setLanguage(AppLanguage.speechLocale())

            if (result != TextToSpeech.LANG_MISSING_DATA || result != TextToSpeech.LANG_NOT_SUPPORTED) {
                // Set the progress listener
                textToSpeech?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        Log.d("TTS", "Speech started: $utteranceId")
                    }

                    override fun onDone(utteranceId: String?) {
                        Log.d("TTS", "Speech finished: $utteranceId")
                        //only reopen the mic to listen for an answer after speaking a prompt
                        //that expects one - not after a plain spoken message (e.g. an error)
                        if (utteranceId == UTTERANCE_ID) {
                            //the in-app voice dialog replaces the system speech dialog
                            startVoiceInput()
                        }
                    }

                    override fun onError(utteranceId: String?) {
                        Log.e("TTS", "Speech error: $utteranceId")
                    }

                    // onRangeStart is available in newer APIs to highlight words as they are spoken
                    override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                        // Handle word highlighting
                    }
                })
            }
        } else {
            Log.e("TTS", "Initialization failed")
        }
    }


//    fun registerCallbackPicture(){
//        startCamera =
//            registerForActivityResult<Intent, ActivityResult>(
//                StartActivityForResult(), object : ActivityResultCallback<ActivityResult?> {
//
//                    override fun onActivityResult(result: ActivityResult?) {
//                        if (result!!.resultCode == Activity.RESULT_OK) {
//                            ivTakePicture?.setImageURI(uri)
//                        }
//                    }
//                })
//
//    }

//    /**
//     * define listener handler after image capture
//     */
//    var startCamera: ActivityResultLauncher<Intent> =
//        registerForActivityResult<Intent, ActivityResult>(
//            StartActivityForResult(), object : ActivityResultCallback<ActivityResult?> {
//
//                override fun onActivityResult(result: ActivityResult?) {
//                    if (result!!.resultCode == Activity.RESULT_OK) {
//                        ivTakePicture?.setImageURI(uri)
//                    }
//                }
//            })

    /**
     * recognize voice and convert to text
     */
    val resultSpeakLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val res = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            if (res != null && res.size > 0) {
                val value = res.firstNotNullOfOrNull { resolveVoiceCandidate(it) }
                if (value != null) applyVoiceValue(value) else onVoiceNotUnderstood(res[0])
            }
        }
    }

    //asks for the microphone once; when denied the system speech dialog is used instead
    private val micPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            showVoiceDialog()
        } else {
            Toast.makeText(requireActivity(), R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
            openSystemVoiceDialog()
        }
    }

    /*
    * turn a recognized sentence into the value the currently selected field needs:
    * number fields -> digits, gender -> a spinner option, other fields -> the text itself.
    * null means the sentence is not a usable answer (noise, unrelated talking)
     */
    private fun resolveVoiceCandidate(text: String): String? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return when {
            hasToBeNumber -> com.israel.cowboyfriend.global.VoiceNumbers.extractNumber(trimmed)
            isGenderField -> findSpinnerOption(spGenderCalf, trimmed)
            else -> trimmed
        }
    }

    //put a recognized value into the field that started the voice input
    private fun applyVoiceValue(value: String) {
        when {
            hasToBeNumber && isMomNumberField ->
                //mom number is picked from the spMoms spinner, not typed freely
                selectMomByNumber(value)
            hasToBeNumber -> etCurrent?.setText(value)
            isGenderField ->
                //gender is picked from the spGenderCalf spinner, not typed freely
                selectInSpinnerOrSpeakError(spGenderCalf, value, R.string.gender_not_found)
            else -> etCurrent?.setText(value)
        }
    }

    //nothing usable was recognized: speak / show the matching error (nothing heard at all stays silent)
    private fun onVoiceNotUnderstood(heard: String?) {
        when {
            heard.isNullOrBlank() -> {}
            hasToBeNumber && isMomNumberField -> speakMessage(resources.getString(R.string.mom_number_not_found))
            hasToBeNumber -> etCurrent?.error = getString(R.string.field_must_be_number)
            isGenderField -> speakMessage(resources.getString(R.string.gender_not_found))
        }
    }

    /*
    * find the spinner option (other than the first "choose" placeholder) that appears in the sentence
     */
    private fun findSpinnerOption(spinner: Spinner?, text: String): String? {
        val adapter = spinner?.adapter ?: return null
        //ignoring the case, and the longest option wins: in English "female" also contains the option "male"
        var found: String? = null
        for (i in 1 until adapter.count) {
            val option = adapter.getItem(i)?.toString() ?: continue
            if (option.isNotBlank() && text.contains(option, ignoreCase = true) && option.length > (found?.length ?: 0)) {
                found = option
            }
        }
        return found
    }

    //the mother that is chosen in the list, or null while the placeholder is selected
    private fun selectedMom(): CowDetails? = momCows.getOrNull((spMoms?.selectedItemPosition ?: 0) - 1)

    /*
    * a mother number was said: the list shows the number with the year (12 ’24), so the cows with that number are searched.
    * one cow is selected; several cows (the number of different years) open the list so the user chooses; none is an error
     */
    private fun selectMomByNumber(number: String) = selectMomByVoice(number.toIntOrNull(), null)

    /*
    * the mother was said: her tag [number] and, when it was said, the last two digits of her birth [year]. one matching cow is
    * selected; several matching cows open the list to choose from; no matching cow is an error message
     */
    private fun selectMomByVoice(number: Int?, year: Int?) {
        val matches = momCows.indices.filter {
            momCows[it].number == number && (year == null || birthYearTwoDigits(momCows[it]) == year)
        }
        when {
            matches.size == 1 -> spMoms?.setSelection(matches[0] + 1)
            matches.size > 1 -> {
                speakMessage(resources.getString(R.string.mom_number_several))
                spMoms?.performClick()
            }
            else -> speakMessage(resources.getString(R.string.mom_number_not_found))
        }
    }

    //one chip for every level of CalvingDifficulty (the same chip as the health problems of the edit window); the chosen one is rust
    private fun buildCalvingDifficultyChips() {
        val group = cgCalvingDifficulty ?: return
        val ctx = context ?: return
        group.removeAllViews()
        CalvingDifficulty.LABELS.forEachIndexed { level, labelRes ->
            val chip = TextView(ctx, null, 0, R.style.Ww_HealthChip)
            chip.setText(labelRes)
            chip.isSelected = level == calvingDifficulty
            chip.setOnClickListener {
                calvingDifficulty = level
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == level
            }
            group.addView(chip)
        }
    }

    //back to "no difficulty": the next calf starts from the usual answer
    private fun resetCalvingDifficulty() {
        calvingDifficulty = CalvingDifficulty.NONE
        val group = cgCalvingDifficulty ?: return
        for (i in 0 until group.childCount) group.getChildAt(i).isSelected = i == CalvingDifficulty.NONE
    }

    //the last two digits of the year of birth of the cow (created_at), or null when the birth date is not known
    private fun birthYearTwoDigits(cow: CowDetails): Int? {
        val created = cow.created_at ?: return null
        return Calendar.getInstance().apply { timeInMillis = created }.get(Calendar.YEAR) % 100
    }

    /*
    * the voice window for the mother: the tag number, a pause, the last two digits of the year of birth, and the word "end"
    * (the window keeps listening, pauses are allowed, and closes only when the last word of a sentence is "end" / "סוף";
    * the Hebrew recognizer may write "end" in Hebrew letters, so "אנד" counts too)
     */
    private fun showMomVoiceDialog() {
        val ctx = context ?: return
        com.israel.cowboyfriend.UI.widget.VoiceInputDialog(
            context = ctx,
            prompt = myTextOrder ?: "",
            freeText = true,
            biasStrings = (0..9).map { it.toString() },
            resolve = { it.trim().takeIf { text -> text.isNotEmpty() } },
            endWords = listOf("סוף", "end", "אנד"),
            onResult = { text ->
                //the first number is the tag of the mother, the second one the year (a four digit year is understood too)
                val query = com.israel.cowboyfriend.global.VoiceNumbers.parseCowQueries(text).firstOrNull()
                if (query == null) speakMessage(resources.getString(R.string.mom_number_not_found))
                else selectMomByVoice(query.number, query.year)
            },
            onFailed = { onVoiceNotUnderstood(it) }
        ).show()
    }

    //the guide window of choosing the mother by voice: a card with the title, the steps and a close button
    private fun showMomGuide() {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_dictation_guide, null, false)
        content.findViewById<TextView>(R.id.tvGuideTitle).setText(R.string.mom_guide_title)
        content.findViewById<TextView>(R.id.tvGuideText).setText(R.string.mom_guide_text)
        //the guide is long: its plate has a limited height and scrolls, so the close button always stays on the screen
        val plateFraction = if (com.israel.cowboyfriend.global.DialogSizing.isLandscape(ctx)) 0.4f else 0.55f
        content.findViewById<View>(R.id.svGuide).layoutParams.height = (ctx.resources.displayMetrics.heightPixels * plateFraction).toInt()
        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            com.israel.cowboyfriend.global.DialogSizing.apply(this, 0.92f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnGuideClose).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    /*
    * search the recognized value in the given spinner (spMoms or spGenderCalf): if it exists,
    * select it there; otherwise speak (using notFoundMessageResId) that it's not in the list
     */
    private fun selectInSpinnerOrSpeakError(spinner: Spinner?, recognizedValue: String, notFoundMessageResId: Int) {
        val adapter = spinner?.adapter
        var foundPosition = -1
        if (adapter != null) {
            for (i in 0 until adapter.count) {
                if (adapter.getItem(i)?.toString() == recognizedValue) {
                    foundPosition = i
                    break
                }
            }
        }

        if (foundPosition >= 0) {
            spinner?.setSelection(foundPosition)
        } else {
            speakMessage(resources.getString(notFoundMessageResId))
        }
    }

    /*
    * speak a plain message, unlike speakNow this does not reopen the mic to listen
    * for an answer afterward
     */
    private fun speakMessage(text: String) {
        val params = Bundle()
        params.putString(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UTTERANCE_ID_MESSAGE)
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID_MESSAGE)
    }


    override fun onStart() {
        super.onStart()
        setFilter()

    }

    private lateinit var takePictureLauncher: ActivityResultLauncher<Uri>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        //initialize text to speech
        textToSpeech = TextToSpeech(requireActivity(), this)

        takePictureLauncher = registerForActivityResult(
            ActivityResultContracts.TakePicture()
        ) { success ->
            //only a picture that was really taken is the photo of the cow; the empty file that a closed camera leaves is removed
            photoCapture.cameraResult(success)?.let { emptyFile ->
                runCatching { context?.contentResolver?.delete(emptyFile, null, null) }
            }
            //the preview shows the photo (a closed camera on a retake keeps the photo that was there)
            photoCapture.photo?.let { ivTakePicture?.setImageURI(it) }
            //viewModel.setCaptureSuccess(success)
            // התוצאה נשמרת ב-ViewModel
        }
        //registerCallbackPicture()
    }

   override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?
    ): View? {
        // Inflate the layout for this fragment
        val view= inflater.inflate(R.layout.fragment_new_calf, container, false)

        initView(view)

        //configure text to speech
        textToSpeech=TextToSpeech(requireActivity()){ status->
            if(status== TextToSpeech.SUCCESS){
                val result = textToSpeech?.setLanguage(AppLanguage.speechLocale())
                if (result== TextToSpeech.LANG_MISSING_DATA
                    || result== TextToSpeech.LANG_NOT_SUPPORTED){
                    Toast.makeText(requireActivity(),"language is not supported", Toast.LENGTH_SHORT).show()
                }
            }
        }

        myViewModelSupbase = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]

       cowTypeArray= context?.resources?.getStringArray(R.array.cow_type)

       val cowTypes = cowTypeArray?.filterNotNull() ?: emptyList()
       spNewCowType?.setItems(cowTypes, 0)
       spNewCowType?.onSelectionChanged = { _, value -> updateFieldsByCowType(value) }
       updateFieldsByCowType(cowTypes.getOrNull(0))

       //the farm name label is handled by the shared binder (the same class the login screen uses)
       farmNameBinder = tvBrand?.let { label -> myViewModelSupbase?.let { FarmNameLabelBinder(label, it) } }
       farmNameBinder?.bind(viewLifecycleOwner)

       setObservers()

       farmNameBinder?.load()

       return view
    }


    /**
     * set observers
     */
    private fun setObservers() {
        myViewModelSupbase?._cowsDetails?.observe(viewLifecycleOwner) {
            if(activity==null) return@observe
            val cows =ArrayList<CowDetails>()
            cows.addAll(it)
            val moms =ArrayList<CharSequence>()
            //placeholder shown by default instead of auto-selecting the first mom number
            moms.add(resources.getString(R.string.select_mom_placeholder))
            //only a cow (not a calf or a bull) can be the mother; the type is saved in Hebrew, so it is compared by position.
            //the same number is used again in other years, so every mother is shown as her number and, after an apostrophe,
            //the last two digits of her birth year ("12 ’24" = cow 12 born in 2024), the year smaller and brown;
            //momCows keeps the cows in the order of the list (after the placeholder)
            momCows = cows.filter { CowLabels.typeIndex(it.cowType) == CowLabels.TYPE_COW }
                .sortedWith(compareBy({ it.number }, { it.created_at }))
            val yearColor = androidx.core.content.ContextCompat.getColor(requireActivity(), R.color.ww_saddle)
            for (mom in momCows) {
                val label = CowLabels.momLabel(mom.number, mom.created_at) ?: "-"
                moms.add(CowLabels.styleMomYear(CowLabels.momLabelForScreen(label), yearColor))
            }
            //custom item layout: bold black text, larger font, so the selected mom
            //number stands out in the spinner
            val adapter =ArrayAdapter(
                requireActivity(), R.layout.item_spinner_mom, moms
            )

            adapter.setDropDownViewResource(R.layout.item_spinner_mom);

        //Attach the adapter to the spinner
            spMoms?.adapter = adapter
        }

    }


    /**
     * show/hide fields according to the selected cow type:
     * calf -> mom fields, cow / first-cow -> number of calvings, bull -> neither
     */
    private fun updateFieldsByCowType(selectedType: Any?) {
        //the position of the selected type in the list of the current language: 0 calf, 1 first-cow, 2 cow, 3 bull
        val typeIndex = cowTypeArray?.indexOf(selectedType) ?: -1
        val isCalf = typeIndex == CowLabels.TYPE_CALF
        val hasCalvings = typeIndex == CowLabels.TYPE_FIRST_COW || typeIndex == CowLabels.TYPE_COW

        val momVisibility = if (isCalf) View.VISIBLE else View.GONE
        tvNumberOfMom?.visibility = momVisibility
        btnMomGuide?.visibility = momVisibility
        //how the calving went is asked only for a calf
        tvCalvingDifficulty?.visibility = momVisibility
        cgCalvingDifficulty?.visibility = momVisibility
        spMoms?.visibility = momVisibility
        ciNumberOfMom?.visibility = momVisibility
        cbWithMomNew?.visibility = momVisibility

        //the ear tag checkbox is for a calf only - clear it when hidden so a stale
        //"checked" value is never saved for another cow type
        cbEarTag?.visibility = momVisibility
        if (!isCalf) {
            cbEarTag?.isChecked = false
        }

        val calvingsVisibility = if (hasCalvings) View.VISIBLE else View.GONE
        tvNumberOfCalvings?.visibility = calvingsVisibility
        //the hidden etNumberOfCalvings stays gone, only its odometer is shown
        odoNumberOfCalvings?.visibility = calvingsVisibility
        ciNumberOfCalvings?.visibility = calvingsVisibility

    }

    /**
     * the odometer shows / edits the value of a hidden EditText (voice input writes to the EditText)
     */
    private fun bindOdometer(odo: com.israel.cowboyfriend.UI.widget.OdometerNumberView?, holder: EditText?) {
        odo?.onNumberChanged = { holder?.setText(it.toString()) }
        holder?.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: android.text.Editable?) {
                odo?.setNumber(s?.toString()?.toIntOrNull())
            }
        })
    }

    /**
     * fixed loading indicator (does not scroll with the form); the horseshoe is an animated vector
     * so it keeps spinning even while the save blocks the main thread
     */
    private fun showLoading() {
        loadingOverlay?.apply {
            alpha = 0f
            visibility = View.VISIBLE
            animate().alpha(1f).setDuration(150).start()
        }
        (ivLoadingSpinner?.drawable as? android.graphics.drawable.Animatable)?.start()
    }

    private fun hideLoading() {
        (ivLoadingSpinner?.drawable as? android.graphics.drawable.Animatable)?.stop()
        loadingOverlay?.visibility = View.GONE
    }

    /**
     * fixed result message at the bottom of the screen, slides in and hides itself
     */
    private fun showResult(success: Boolean) {
        showMessage(success, if (success) R.string.cow_saved else R.string.cow_save_failed)
    }

    /**
     * the same fixed message at the bottom of the screen, with any text: a success (green) or a failure (red) icon
     */
    private fun showMessage(success: Boolean, textRes: Int) {
        val banner = resultBanner ?: return
        ivResultIcon?.setImageResource(if (success) R.drawable.ic_banner_success else R.drawable.ic_banner_fail)
        tvResultText?.setText(textRes)
        resultHandler.removeCallbacks(hideResultRunnable)
        banner.visibility = View.VISIBLE
        banner.alpha = 0f
        banner.translationY = 80 * resources.displayMetrics.density
        banner.animate().alpha(1f).translationY(0f).setDuration(220).start()
        resultHandler.postDelayed(hideResultRunnable, RESULT_BANNER_MILLIS)
    }

    private fun hideResult() {
        resultHandler.removeCallbacks(hideResultRunnable)
        val banner = resultBanner ?: return
        banner.animate().alpha(0f).translationY(80 * resources.displayMetrics.density).setDuration(200)
            .withEndAction { banner.visibility = View.GONE }.start()
    }

    /**
     * the cow cannot be saved without a picture: tells the user, scrolls the form to the picture and shakes the photo and the
     * camera button, so it is clear what is missing (the form may be scrolled far from it)
     */
    private fun showPhotoRequired() {
        showMessage(false, R.string.photo_required)
        ivTakePicture?.let { photoView ->
            photoView.requestRectangleOnScreen(android.graphics.Rect(0, 0, photoView.width, photoView.height), false)
            shake(photoView)
        }
        ciTakePicture?.let { shake(it) }
    }

    //a short shake from side to side
    private fun shake(target: View) {
        val distance = 10 * resources.displayMetrics.density
        android.animation.ObjectAnimator.ofFloat(target, View.TRANSLATION_X, 0f, -distance, distance, -distance * 0.6f, distance * 0.6f, 0f)
            .setDuration(400)
            .start()
    }

    //the picture is cleared (after the cow was saved): the preview shows the empty frame again
    private fun resetPhoto() {
        photoCapture.clear()
        ivTakePicture?.setImageResource(R.drawable.ic_photo_placeholder)
    }

    /**
     * show whether the current location was captured (the coordinates themselves are not shown)
     */
    private fun setLocationSaved(saved: Boolean) {
        ivLocationStatus?.setImageResource(if (saved) R.drawable.ic_location_saved else R.drawable.ic_location_unsaved)
        tvLocationStatus?.setText(if (saved) R.string.location_saved else R.string.location_not_saved)
        tvLocationStatus?.setTextColor(
            ContextCompat.getColor(requireContext(), if (saved) R.color.ww_turquoise_dark else R.color.ww_rust_dark)
        )
        if (saved) {
            ivLocationStatus?.scaleX = 0.6f
            ivLocationStatus?.scaleY = 0.6f
            ivLocationStatus?.animate()?.scaleX(1f)?.scaleY(1f)?.setDuration(250)?.start()
        }
    }

    /**
     * the day shown on the date plaque (today until another one is chosen), as a calendar; the time of day is not
     * important, it is added when the cow is saved
     */
    private var selectedDate: Calendar = Calendar.getInstance()

    //shows the chosen day on the plaque in the same format as before (dd/MM/yy)
    private fun showSelectedDate() {
        tvDate?.text = getStringFromCalendar(selectedDate, "dd/MM/yy", requireActivity())
    }

    //the chosen day with the current time of day, in milliseconds: saved as the birth date (created_at) of the new cow
    private fun selectedDateMillis(): Long {
        val now = Calendar.getInstance()
        val result = selectedDate.clone() as Calendar
        result.set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY))
        result.set(Calendar.MINUTE, now.get(Calendar.MINUTE))
        result.set(Calendar.SECOND, now.get(Calendar.SECOND))
        return result.timeInMillis
    }

    /**
     * the date window (parchment card, wheels in the app colors): choose a day other than today for the new cow.
     * the day cannot be in the future; the "today" button goes back to today
     */
    private fun showDatePickerDialog() {
        val ctx = context ?: return
        val content = LayoutInflater.from(ctx).inflate(R.layout.dialog_date_picker, null, false)
        val picker = content.findViewById<android.widget.DatePicker>(R.id.datePicker)
        picker.maxDate = System.currentTimeMillis()
        picker.updateDate(
            selectedDate.get(Calendar.YEAR),
            selectedDate.get(Calendar.MONTH),
            selectedDate.get(Calendar.DAY_OF_MONTH)
        )

        val dialog = android.app.Dialog(ctx).apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            DialogSizing.apply(this, 0.94f)
            window?.setDimAmount(0.55f)
        }
        content.findViewById<View>(R.id.btnDateOk).setOnClickListener {
            selectedDate = Calendar.getInstance().apply { set(picker.year, picker.month, picker.dayOfMonth) }
            showSelectedDate()
            dialog.dismiss()
        }
        content.findViewById<View>(R.id.btnDateToday).setOnClickListener {
            selectedDate = Calendar.getInstance()
            showSelectedDate()
            dialog.dismiss()
        }
        content.findViewById<View>(R.id.btnDateCancel).setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    private fun initView(view: View?) {
        ciNumberOfCalf=view?.findViewById(R.id.ciNumberOfCalf)
        etNumberOfCalf =view?.findViewById(R.id.etNumberOfCalf)
        //etNumberOfCalf is the hidden value holder; the odometer shows / edits it (voice input writes to the EditText)
        bindOdometer(view?.findViewById(R.id.odoNumberOfCalf), etNumberOfCalf)
        spGenderCalf=view?.findViewById(R.id.spGenderCalf)
        //custom item layout: bold black text, larger font - same as spMoms
        val genderOptions = resources.getStringArray(R.array.gender_options).toList()
        val genderAdapter = ArrayAdapter(requireActivity(), R.layout.item_spinner_mom, genderOptions)
        genderAdapter.setDropDownViewResource(R.layout.item_spinner_mom)
        spGenderCalf?.adapter = genderAdapter
        ciGenderOfCalf =view?.findViewById(R.id.ciGenderOfCalf)
        ciNumberOfMom =view?.findViewById(R.id.ciNumberOfMom)
        ciTakePicture =view?.findViewById(R.id.ciTakePicture)
        ivTakePicture =view?.findViewById(R.id.ivTakePicture)
        tvDate=view?.findViewById(R.id.tvDate)
        ciSave=view?.findViewById(R.id.ciSave)
        etComments=view?.findViewById(R.id.etComments)
        //after the keyboard opened, scroll so the comments field and a bit below it stay visible
        etComments?.setOnFocusChangeListener { v, hasFocus ->
            if (hasFocus) {
                v.postDelayed({
                    v.requestRectangleOnScreen(android.graphics.Rect(0, 0, v.width, v.height + 200), false)
                }, 350)
            }
        }
        ciComments=view?.findViewById(R.id.ciComments)
        loadingOverlay=view?.findViewById(R.id.loadingOverlay)
        ivLoadingSpinner=view?.findViewById(R.id.ivLoadingSpinner)
        resultBanner=view?.findViewById(R.id.resultBanner)
        ivResultIcon=view?.findViewById(R.id.ivResultIcon)
        tvResultText=view?.findViewById(R.id.tvResultText)
        resultBanner?.setOnClickListener { hideResult() }
        tvLocationLatitude=view?.findViewById(R.id.tvLocationLatitude)
        tvLocationLongitude=view?.findViewById(R.id.tvLocationLongitude)
        btnSaveLocation=view?.findViewById(R.id.btnSaveLocation)
        btnSaveLocation?.setOnClickListener {
            btnSaveLocation?.text=requireActivity().resources.getString(R.string.load)
            gotoMySingleLocation()
        }


        cbWithMomNew = view?.findViewById(R.id.cbWithMomNew)
        cbEarTag = view?.findViewById(R.id.cbEarTag)
        tvNumberOfMom = view?.findViewById(R.id.tvNumberOfMom)
        tvNumberOfCalvings = view?.findViewById(R.id.tvNumberOfCalvings)
        tvComments = view?.findViewById(R.id.tvComments)
        etNumberOfCalvings = view?.findViewById(R.id.etNumberOfCalvings)
        tvBrand = view?.findViewById(R.id.tvBrand)
        //voice input and saving keep using the hidden EditText, the odometer is kept in sync with it
        odoNumberOfCalvings = view?.findViewById(R.id.odoNumberOfCalvings)
        bindOdometer(odoNumberOfCalvings, etNumberOfCalvings)
        ciNumberOfCalvings = view?.findViewById(R.id.ciNumberOfCalvings)
        ivLocationStatus = view?.findViewById(R.id.ivLocationStatus)
        tvLocationStatus = view?.findViewById(R.id.tvLocationStatus)
        //no location captured yet
        setLocationSaved(false)

        spNewCowType = view?.findViewById(R.id.spNewCowType)
        spMoms= view?.findViewById(R.id.spMoms)
        //the small "?" next to the title of the mother opens the guide of choosing her by voice
        btnMomGuide = view?.findViewById(R.id.btnMomGuide)
        btnMomGuide?.setOnClickListener { showMomGuide() }

        //how the calving went (calf only): one chip for every level, one of them is chosen
        tvCalvingDifficulty = view?.findViewById(R.id.tvCalvingDifficulty)
        cgCalvingDifficulty = view?.findViewById(R.id.cgCalvingDifficulty)
        buildCalvingDifficultyChips()

        //the plaque shows today, tapping it opens the date window to choose another day (the birth date of the cow)
        showSelectedDate()
        tvDate?.setOnClickListener { showDatePickerDialog() }

        ciNumberOfCalf?.setOnClickListener {
            isMomNumberField=false
            isGenderField=false
            speakNow(getString(R.string.voice_prompt_cow_number),etNumberOfCalf,true)
        }
        ciGenderOfCalf?.setOnClickListener {
            isMomNumberField=false
            isGenderField=true
            speakNow(getString(R.string.voice_prompt_cow_gender),false)
        }
        ciNumberOfMom?.setOnClickListener {
            isMomNumberField=true
            isGenderField=false
            speakNow(getString(R.string.voice_prompt_mom_number),true)
        }
        ciNumberOfCalvings?.setOnClickListener {
            isMomNumberField=false
            isGenderField=false
            speakNow(getString(R.string.voice_prompt_calvings_number),etNumberOfCalvings,true)
        }
        ciComments?.setOnClickListener {
            isMomNumberField=false
            isGenderField=false
            speakNow(getString(R.string.voice_prompt_comment),etComments,false)
        }

        ciTakePicture?.setOnClickListener {
            takePicture()
        }

        ciSave?.setOnClickListener {
            //a picture of the cow is a must: without it nothing is saved, and the user is told what is missing
            val photo = photoCapture.photo
            if (photo == null) {
                showPhotoRequired()
                return@setOnClickListener
            }
            //fixed loading overlay instead of the old ProgressBar
            showLoading()
            // delay to enable visible the progress bar
            Handler(Looper.getMainLooper()).postDelayed({
                    myViewModelSupbase?.uploadCowImage(photo,requireContext(),
                        object :
                        CowStorageRespose {
                            override fun onRequestResult(url: String) {
                                //the picture is on the phone (a path of a file): it is sent to the storage together with the cow when there is a network
                                var myUrl=url
                                insertCowDetails(myUrl)
                            }

                            //upload failed: stop the loading overlay and tell the user
                            override fun onError() {
                                hideLoading()
                                showResult(false)
                            }

                            /**
                             * insert cow to database
                             */
                      private fun insertCowDetails(myUrl: String) {

                             val supabase=   myViewModelSupbase?.getSupabase()

                             //no connection object: nothing can be saved, do not leave the overlay on
                             if(supabase==null) {
                                 hideLoading()
                                 showResult(false)
                                 return
                             }

                             val lat: Double?= tvLocationLatitude?.text.toString().toDoubleOrNull()
                             val long: Double?= tvLocationLongitude?.text.toString().toDoubleOrNull()
                             //the type is saved as the Hebrew text of its position, whatever the language of the app is
                             val typeIndex = cowTypeArray?.indexOf(spNewCowType?.selectedItem?.toString()) ?: -1
                             val cowType = CowLabels.storedType(typeIndex) ?: spNewCowType?.selectedItem.toString()

                             var with_mom: Long? = null
                             if(typeIndex == CowLabels.TYPE_CALF
                                 && cbWithMomNew?.isChecked==true){
                                 with_mom=Calendar.getInstance().timeInMillis
                             }



                             var cow:CowDetails?=null
                             if(lat!=null && long!=null) {
                                 cow=CowDetails(
                                     number=etNumberOfCalf?.text.toString().toIntOrNull(),
                                     number_mom=selectedMom()?.number,
                                     gender=CowLabels.storedGenderFromSpinner(spGenderCalf?.selectedItemPosition ?: 0),
                                     image_url=myUrl,
                                     user_id=myViewModelSupbase?.currentEmail(),
                                     comment=etComments?.text.toString(),
                                     lat,
                                     long,
                                     Calendar.getInstance().timeInMillis,
                                     Calendar.getInstance().timeInMillis,
                                     cowType,
                                     with_mom,
                                     cbEarTag?.isChecked == true
                                 )
                             }else{
                                 cow=CowDetails(
                                     number=etNumberOfCalf?.text.toString().toIntOrNull(),
                                     number_mom=selectedMom()?.number,
                                     gender=CowLabels.storedGenderFromSpinner(spGenderCalf?.selectedItemPosition ?: 0),
                                     image_url=myUrl,
                                     user_id=myViewModelSupbase?.currentEmail(),
                                     comment=etComments?.text.toString(),
                                     null,
                                     null,
                                     null,
                                     Calendar.getInstance().timeInMillis,
                                     cowType,
                                     with_mom,
                                     cbEarTag?.isChecked == true
                                 )
                             }

                             cow.isMarkedTag = cbEarTag?.isChecked == true
                             //the day on the plaque is the birth date of the cow (created_at in the table)
                             cow.created_at = selectedDateMillis()

                             //mom number only for a calf, number of calvings only for a cow / first-cow
                             if(typeIndex != CowLabels.TYPE_CALF){
                                 cow.number_mom=null
                             } else {
                                 //the exact cow that was chosen as the mother (the number alone can belong to cows of other years)
                                 cow.momId = selectedMom()?.id
                                 cow.calvingDifficulty = calvingDifficulty
                             }
                             if(typeIndex == CowLabels.TYPE_FIRST_COW || typeIndex == CowLabels.TYPE_COW){
                                 cow.num_of_calvings=etNumberOfCalvings?.text.toString().toIntOrNull()
                             }

                             myViewModelSupbase?.dbInsertCowDetails(cow,object : CowRepositoryCB {

                                 override fun onRequestResult(result: Int) {
                                     //the insert finished: stop the loading overlay and show the success / failure banner
                                     hideLoading()
                                     showResult(result==1)
                                     if (result==1) {
                                         resetCalvingDifficulty()
                                         //the next cow needs its own picture
                                         resetPhoto()
                                     }
                                 }
                             })
                             }

                        })
            }, 500)
        }

    }

    /*
    Take a picture
     */
    private fun takePicture() {
//        val values=ContentValues()
//        values.put(MediaStore.Images.Media.TITLE, "New Picture")
//        values.put(MediaStore.Images.Media.DESCRIPTION, "From Camera")
//        uri=requireContext().contentResolver.insert(
//            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values        )
//        val cameraIntent=Intent(MediaStore.ACTION_IMAGE_CAPTURE)
//        cameraIntent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
//
        //the file for the picture is only a target: it becomes the photo of the cow when the camera says a picture was taken
        val target = createImageUri()
        photoCapture.cameraOpened(target)
        takePictureLauncher.launch(target)
    }


    private fun createImageUri(): Uri {
        val contentValues=ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "IMG_${System.currentTimeMillis()}")
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
        }
        return requireContext().contentResolver.insert(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues
        ) ?: throw IllegalStateException("Failed to create image URI")

    }


        /**
     * open the in-app voice dialog (microphone permission and a recognition service are required,
     * otherwise fall back to the system speech dialog)
     */
    private fun startVoiceInput() {
        activity?.runOnUiThread {
            val ctx = context ?: return@runOnUiThread
            if (!android.speech.SpeechRecognizer.isRecognitionAvailable(ctx)) {
                openSystemVoiceDialog()
            } else if (ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                micPermissionLauncher.launch(android.Manifest.permission.RECORD_AUDIO)
            } else {
                showVoiceDialog()
            }
        }
    }

    private fun showVoiceDialog() {
        //the mother has her own way: tag number, pause, year, "end"
        if (isMomNumberField) {
            showMomVoiceDialog()
            return
        }
        val ctx = context ?: return
        val freeText = !hasToBeNumber && !isGenderField
        val bias = when {
            isGenderField -> (1 until (spGenderCalf?.adapter?.count ?: 0))
                .mapNotNull { spGenderCalf?.adapter?.getItem(it)?.toString() }
            hasToBeNumber -> (0..9).map { it.toString() }
            else -> emptyList()
        }
        com.israel.cowboyfriend.UI.widget.VoiceInputDialog(
            context = ctx,
            prompt = myTextOrder ?: "",
            freeText = freeText,
            biasStrings = bias,
            resolve = { resolveVoiceCandidate(it) },
            onResult = { applyVoiceValue(it) },
            onFailed = { onVoiceNotUnderstood(it) }
        ).show()
    }

        /**
     * open dialog to accept voice
     */
    private fun openSystemVoiceDialog(){

        val recognizerIntent=Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_PROMPT, myTextOrder)
        recognizerIntent.putExtra(
            RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
        )
        recognizerIntent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
        //recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS,  Long(2000))
        // Set longer silence detection
        //recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L) // 5 seconds
        //recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 5000L) // 5 seconds
        //recognizerIntent.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 5000L)
        try {
            resultSpeakLauncher.launch(recognizerIntent)
        } catch (a: ActivityNotFoundException) {
            Toast.makeText(requireActivity(), "Recogniser not present", Toast.LENGTH_SHORT).show()
        }
    }



    //convert text to speak
    fun speakNow(text: String, etCurrent: EditText?,hasToBeNumber:Boolean) {
        this.myTextOrder = text
        this.hasToBeNumber = hasToBeNumber
        this.etCurrent=etCurrent
        val params = Bundle()
        params.putString(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UTTERANCE_ID)
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
    }

    //convert text to speak
    fun speakNow(text: String,hasToBeNumber:Boolean) {
        this.myTextOrder = text
        this.hasToBeNumber = hasToBeNumber
        val params = Bundle()
        params.putString(RecognizerIntent.EXTRA_LANGUAGE, AppLanguage.speechTag())
        params.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, UTTERANCE_ID)
        textToSpeech?.speak(text, TextToSpeech.QUEUE_FLUSH, params, UTTERANCE_ID)
    }

    override fun onDestroy() {
        if (textToSpeech != null) {
            textToSpeech?.stop()
            textToSpeech?.shutdown()
        }
        activity?.unregisterReceiver(brdReceiver)
        super.onDestroy()
    }

    /**
     * get current location from gps
     */
    private fun gotoMySingleLocation() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activity?.startForegroundService(Intent(context, ServiceFindSingleLocation::class.java))
        } else {
            activity?.startService(Intent(context, ServiceFindSingleLocation::class.java))
        }
    }

    /**
     * define broadcast receiver for getting current location
     */
    private val brdReceiver = object : BroadcastReceiver() {
        override fun onReceive(arg0: Context, inn: Intent) {
            //accept currentAlarm
            if (inn.action == GET_CURRENT_SINGLE_LOCATION_KEY) {

                val latitude = inn.extras?.getDouble(CURRENT_LOCATION_LATITUDE)
                val longitude = inn.extras?.getDouble(CURRENT_LOCATION_LONGITUDE)

                if (latitude != null && longitude != null) {
                    tvLocationLatitude?.text = latitude.toString()
                    tvLocationLongitude?.text = longitude.toString()
                    btnSaveLocation?.text=requireActivity().resources.getString(R.string.save_location)
                    //location arrived: switch the indicator to saved
                    setLocationSaved(true)

                } else {
                    Toast.makeText(activity, "error in location2", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun setFilter() {
        val filter = IntentFilter(GET_CURRENT_SINGLE_LOCATION_KEY)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity?.registerReceiver(brdReceiver, filter, AppCompatActivity.RECEIVER_EXPORTED)
        } else {
            ContextCompat.registerReceiver(
                requireActivity(),
                brdReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

}