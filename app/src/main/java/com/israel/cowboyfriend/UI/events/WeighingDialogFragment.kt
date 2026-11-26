package com.israel.cowboyfriend.UI.events

import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.DatePicker
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.animalform.VoiceController
import com.israel.cowboyfriend.UI.animalform.WeightField
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.util.Calendar

/**
 * The window of the weighings of one animal (the weight chip of its card): a new weighing (why, how much with the odometer or the voice, which day) and
 * the two latest weighings, with the average gain a day since the weighing before; when there are more, "all weighings" opens the history screen
 * ([WeighingHistoryDialogFragment]). a weighing can be deleted (a wrong number is deleted and entered again). it saves through the view model, so it
 * works without a network. after a weighing was added or deleted it sends a fragment result under [resultKey], so the card that opened it can draw
 * its chip again
 */
class WeighingDialogFragment : DialogFragment() {

    private val voice = VoiceController(this) { null }
    private var viewModel: MyViewModelSupbase? = null
    private var weightField: WeightField? = null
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
            dateText.text = WeighingRows.day(day)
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
        val link = view.findViewById<TextView>(R.id.tvWeighingAll)
        link.paintFlags = link.paintFlags or Paint.UNDERLINE_TEXT_FLAG
        link.setOnClickListener { openHistory() }
        //a change made on the history screen (or one that comes from the server) shows here too
        viewModel?._cowsDetails?.observe(viewLifecycleOwner) { showList(view) }
        showList(view)
        return view
    }

    //a window in the style of the app (transparent around the card, not wider than the other windows); the keyboard pushes it up
    override fun onStart() {
        super.onStart()
        val shown = dialog ?: return
        shown.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        shown.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        shown.window?.setDimAmount(WeighingRows.DIM)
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
            chip.setText(WeighingRows.labelOf(option))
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
            WeighingKind.WEANING -> animal?.weanedAt
            WeighingKind.REGULAR -> null
        }
        return known ?: System.currentTimeMillis()
    }

    //the two latest weighings under the form, and the link to the screen of all of them when there are more
    private fun showList(view: View) {
        val list = view.findViewById<ViewGroup>(R.id.llWeighingList)
        val all = Weighings.newestFirst(cow()?.weighings.orEmpty())
        val link = view.findViewById<TextView>(R.id.tvWeighingAll)
        link.visibility = if (all.size > RECENT_COUNT) View.VISIBLE else View.GONE
        link.text = getString(R.string.weighing_all, all.size)
        showTotal(view.findViewById(R.id.tvWeighingTotal), all)
        WeighingRows.fill(list, all, RECENT_COUNT) { weighing -> delete(weighing, view) }
        if (all.isEmpty()) {
            list.addView(TextView(requireContext()).apply {
                setText(R.string.weighing_list_empty)
                setTextColor(requireContext().getColor(R.color.ww_ink_soft))
                textSize = 15f
            })
        }
    }

    //"total gain +25 kg · in 10 days" (no days when both are of the same day); hidden while there is one weighing or none
    private fun showTotal(line: TextView, all: List<Weighing>) {
        val summary = Weighings.summary(all)
        line.visibility = if (summary == null) View.GONE else View.VISIBLE
        if (summary == null) return
        val days = summary.days.toInt()
        val total = getString(R.string.weighing_total, WeighingRows.signed(summary.gain))
        line.text = if (days < 1) total else total + " · " + resources.getQuantityString(R.plurals.weighing_days, days, days)
    }

    private fun delete(weighing: Weighing, view: View) {
        WeighingRows.confirmDelete(requireContext(), weighing) {
            if (viewModel?.weighings?.delete(cowId, weighing) == true) changed(view)
            else Toast.makeText(requireContext(), R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
        }
    }

    //the history screen opens over this window (once, also after a double tap)
    private fun openHistory() {
        val manager = parentFragmentManager
        if (manager.isStateSaved || manager.findFragmentByTag(WeighingHistoryDialogFragment.TAG) != null) return
        WeighingHistoryDialogFragment.newInstance(cowId).show(manager, WeighingHistoryDialogFragment.TAG)
    }

    //the date window of the app, up to today: today is "now", another day is its noon
    private fun pickDay(onPicked: (Long) -> Unit) {
        val content = layoutInflater.inflate(R.layout.dialog_date_picker, null, false)
        content.findViewById<TextView>(R.id.tvDateTitle).setText(R.string.weighing_date_title)
        val picker = content.findViewById<DatePicker>(R.id.datePicker)
        picker.maxDate = System.currentTimeMillis()
        val start = Calendar.getInstance().apply { timeInMillis = day }
        picker.updateDate(start.get(Calendar.YEAR), start.get(Calendar.MONTH), start.get(Calendar.DAY_OF_MONTH))
        val window = WeighingRows.smallWindow(requireContext(), content, DATE_WIDTH)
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

    companion object {
        private const val ARG_COW_ID = "cowId"
        private const val STATE_KIND = "kind"
        private const val STATE_DAY = "day"
        private const val STATE_DAY_CHOSEN = "dayChosen"
        private const val NOON = 12
        private const val WIDTH = 0.92f
        private const val DATE_WIDTH = 0.94f
        //how many weighings the window shows; the others are on the history screen
        private const val RECENT_COUNT = 2
        const val TAG = "WeighingDialogFragment"

        /** the key of the fragment result that says that the weighings of this animal changed */
        fun resultKey(cowId: Int) = "weighings_changed_$cowId"

        fun newInstance(cowId: Int) = WeighingDialogFragment().apply { arguments = Bundle().apply { putInt(ARG_COW_ID, cowId) } }
    }
}
