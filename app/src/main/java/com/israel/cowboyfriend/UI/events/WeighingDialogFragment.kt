package com.israel.cowboyfriend.UI.events

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.DatePicker
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.VoiceController
import com.israel.cowboyfriend.UI.animalform.WeightField
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * The window of the weighings of one animal (the weight chip of its card): a new weighing (why, how much with the odometer or the voice, which day) and
 * the list of the weighings that are saved, the latest first, with the average gain a day since the weighing before. a weighing can be deleted (a wrong
 * number is deleted and entered again). it saves through the view model, so it works without a network. after a weighing was added or deleted it
 * sends a fragment result under [resultKey], so the card that opened it can draw its chip again
 */
class WeighingDialogFragment : DialogFragment() {

    private val voice = VoiceController(this) { null }
    private var viewModel: MyViewModelSupbase? = null
    private var weightField: WeightField? = null
    private val dayFormat = SimpleDateFormat("dd/MM/yy", Locale.US)

    private var kind = WeighingKind.REGULAR
    private var day = System.currentTimeMillis()
    //a day that the user chose stays when the kind is changed
    private var dayChosen = false

    private val cowId: Int get() = arguments?.getInt(ARG_COW_ID) ?: 0

    private fun cow(): Cow? = viewModel?.weighings?.cowOf(cowId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
        voice.start()
        savedInstanceState?.let {
            kind = WeighingKind.fromStored(it.getString(STATE_KIND))
            day = it.getLong(STATE_DAY, day)
            dayChosen = it.getBoolean(STATE_DAY_CHOSEN)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(STATE_KIND, kind.stored)
        outState.putLong(STATE_DAY, day)
        outState.putBoolean(STATE_DAY_CHOSEN, dayChosen)
    }

    override fun onDestroy() {
        voice.release()
        super.onDestroy()
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.dialog_weighing, container, false)
        viewModel = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        val animal = cow()
        if (animal == null) {
            //the list of the cows is not there (the app was started again): the window closes
            view.post { dismissAllowingStateLoss() }
            return view
        }
        view.findViewById<TextView>(R.id.tvWeighingTitle).text =
            getString(R.string.weighing_title, getString(R.string.card_cow_number, CowLabels.cowIdLabel(animal)))
        weightField = WeightField(view, voice)
        val dateText = view.findViewById<TextView>(R.id.tvWeighingDate)
        fun showDay() {
            dateText.text = dayFormat.format(Date(day))
        }
        buildKindChips(view.findViewById(R.id.cgWeighingKind)) { showDay() }
        showDay()
        view.findViewById<View>(R.id.llWeighingDate).setOnClickListener {
            pickDay { chosen ->
                day = chosen
                dayChosen = true
                showDay()
            }
        }
        view.findViewById<View>(R.id.btnWeighingSave).setOnClickListener { onSave(view) }
        view.findViewById<View>(R.id.btnWeighingClose).setOnClickListener { dismiss() }
        showList(view)
        return view
    }

    //a window in the style of the app (transparent around the card, not wider than the other windows); the keyboard pushes it up
    override fun onStart() {
        super.onStart()
        val shown = dialog ?: return
        shown.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        shown.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        shown.window?.setDimAmount(DIM)
        DialogSizing.apply(shown, WIDTH)
    }

    //the save button: a problem is written under the form, otherwise the weighing is added and the form is ready for the next one
    private fun onSave(view: View) {
        val problem = save()
        val error = view.findViewById<TextView>(R.id.tvWeighingError)
        error.visibility = if (problem == null) View.GONE else View.VISIBLE
        if (problem != null) {
            error.setText(problem)
            return
        }
        weightField?.clear()
        Toast.makeText(requireContext(), R.string.weighing_saved, Toast.LENGTH_SHORT).show()
        changed(view)
    }

    //saves the weight that was entered; gives back the text of the problem, or null when it was saved
    private fun save(): Int? {
        val weight = Weighings.parseKg(weightField?.text) ?: return R.string.weighing_invalid
        //an animal is born once: a second birth weight is a mistake (the first one is deleted to correct it)
        if (kind == WeighingKind.BIRTH && cow()?.weighings?.any { it.kind == WeighingKind.BIRTH } == true) return R.string.weighing_birth_exists
        return if (viewModel?.weighings?.add(cowId, weight, day, kind) == true) null else R.string.cow_save_failed
    }

    //the list is drawn again and the card that opened the window is told
    private fun changed(view: View) {
        showList(view)
        parentFragmentManager.setFragmentResult(resultKey(cowId), Bundle.EMPTY)
    }

    //one chip for each kind; the chosen one is rust. a birth weight and a weaning weight start on the day of the birth and of the weaning when it is known
    private fun buildKindChips(group: ViewGroup, onDayChanged: () -> Unit) {
        group.removeAllViews()
        for (option in listOf(WeighingKind.REGULAR, WeighingKind.WEANING, WeighingKind.BIRTH)) {
            val chip = TextView(requireContext(), null, 0, R.style.Ww_HealthChip)
            chip.setText(labelOf(option))
            chip.isSelected = option == kind
            chip.tag = option
            chip.setOnClickListener {
                kind = option
                for (i in 0 until group.childCount) group.getChildAt(i).isSelected = group.getChildAt(i).tag == option
                if (!dayChosen) {
                    day = usualDay(option)
                    onDayChanged()
                }
            }
            group.addView(chip)
        }
    }

    private fun usualDay(of: WeighingKind): Long {
        val animal = cow()
        val known = when (of) {
            WeighingKind.BIRTH -> animal?.created_at
            WeighingKind.WEANING -> (animal as? Calf)?.weanedAt
            WeighingKind.REGULAR -> null
        }
        return known ?: System.currentTimeMillis()
    }

    //the rows of the weighings under the form
    private fun showList(view: View) {
        val list = view.findViewById<ViewGroup>(R.id.llWeighingList)
        list.removeAllViews()
        val weighings = Weighings.newestFirst(cow()?.weighings.orEmpty())
        if (weighings.isEmpty()) {
            list.addView(TextView(requireContext()).apply {
                setText(R.string.weighing_list_empty)
                setTextColor(requireContext().getColor(R.color.ww_ink_soft))
                textSize = 15f
            })
            return
        }
        weighings.forEachIndexed { index, weighing ->
            val row = layoutInflater.inflate(R.layout.item_weighing_row, list, false)
            row.findViewById<TextView>(R.id.tvWeighingRowTitle).text =
                getString(R.string.weighing_row_title, dayFormat.format(Date(weighing.weighedAt)), Weighings.kgText(weighing.weightKg))
            row.findViewById<TextView>(R.id.tvWeighingRowDetail).text = detailOf(weighing, weighings.getOrNull(index + 1))
            row.findViewById<View>(R.id.ivWeighingDelete).setOnClickListener { confirmDelete(weighing, view) }
            list.addView(row)
        }
    }

    //why it was weighed, and the gain a day since the weighing before it (none for the first one, or for two of the same day)
    private fun detailOf(weighing: Weighing, before: Weighing?): String {
        val label = getString(labelOf(weighing.kind))
        val gain = before?.let { Weighings.dailyGain(it, weighing) } ?: return label
        //the mark keeps the sign on the left of the number also in Hebrew
        return label + " · " + getString(R.string.weighing_daily_gain, "‎" + String.format(Locale.US, "%+.2f", gain))
    }

    private fun confirmDelete(weighing: Weighing, view: View) {
        val question = layoutInflater.inflate(R.layout.dialog_confirm, null, false)
        question.findViewById<TextView>(R.id.tvConfirmTitle).setText(R.string.weighing_delete_title)
        question.findViewById<TextView>(R.id.tvConfirmMessage).text =
            getString(R.string.weighing_delete_message, Weighings.kgText(weighing.weightKg), dayFormat.format(Date(weighing.weighedAt)))
        question.findViewById<TextView>(R.id.btnConfirmYes).setText(R.string.weighing_delete)
        question.findViewById<TextView>(R.id.btnConfirmNo).setText(R.string.voice_cancel)
        val ask = smallWindow(question, QUESTION_WIDTH)
        question.findViewById<View>(R.id.btnConfirmNo).setOnClickListener { ask.dismiss() }
        question.findViewById<View>(R.id.btnConfirmYes).setOnClickListener {
            ask.dismiss()
            if (viewModel?.weighings?.delete(cowId, weighing) == true) changed(view)
            else Toast.makeText(requireContext(), R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
        }
        ask.show()
    }

    //the date window of the app, up to today: today is "now", another day is its noon
    private fun pickDay(onPicked: (Long) -> Unit) {
        val content = layoutInflater.inflate(R.layout.dialog_date_picker, null, false)
        content.findViewById<TextView>(R.id.tvDateTitle).setText(R.string.weighing_date_title)
        val picker = content.findViewById<DatePicker>(R.id.datePicker)
        picker.maxDate = System.currentTimeMillis()
        val start = Calendar.getInstance().apply { timeInMillis = day }
        picker.updateDate(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
        val window = smallWindow(content, DATE_WIDTH)
        content.findViewById<View>(R.id.btnDateOk).setOnClickListener {
            val now = Calendar.getInstance()
            val chosen = Calendar.getInstance().apply { set(picker.year, picker.month, picker.dayOfMonth) }
            val today = chosen.get(Calendar.YEAR) == now.get(Calendar.YEAR) && chosen.get(Calendar.DAY_OF_YEAR) == now.get(Calendar.DAY_OF_YEAR)
            if (!today) chosen.set(Calendar.HOUR_OF_DAY, NOON)
            onPicked(chosen.timeInMillis)
            window.dismiss()
        }
        content.findViewById<View>(R.id.btnDateToday).setOnClickListener {
            onPicked(System.currentTimeMillis())
            window.dismiss()
        }
        content.findViewById<View>(R.id.btnDateCancel).setOnClickListener { window.dismiss() }
        window.show()
    }

    //a window over this one (the question of a delete, the date), in the style of the app
    private fun smallWindow(content: View, widthFraction: Float): Dialog = Dialog(requireContext()).apply {
        requestWindowFeature(Window.FEATURE_NO_TITLE)
        setContentView(content)
        window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        DialogSizing.apply(this, widthFraction)
        window?.setDimAmount(DIM)
    }

    private fun labelOf(of: WeighingKind): Int = when (of) {
        WeighingKind.BIRTH -> R.string.weighing_kind_birth
        WeighingKind.WEANING -> R.string.weighing_kind_weaning
        WeighingKind.REGULAR -> R.string.weighing_kind_regular
    }

    companion object {
        private const val ARG_COW_ID = "cowId"
        private const val STATE_KIND = "kind"
        private const val STATE_DAY = "day"
        private const val STATE_DAY_CHOSEN = "dayChosen"
        private const val NOON = 12
        private const val WIDTH = 0.92f
        private const val QUESTION_WIDTH = 0.9f
        private const val DATE_WIDTH = 0.94f
        private const val DIM = 0.55f
        const val TAG = "WeighingDialogFragment"

        /** the key of the fragment result that says that the weighings of this animal changed */
        fun resultKey(cowId: Int) = "weighings_changed_$cowId"

        fun newInstance(cowId: Int) = WeighingDialogFragment().apply { arguments = Bundle().apply { putInt(ARG_COW_ID, cowId) } }
    }
}
