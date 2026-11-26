package com.israel.cowboyfriend.UI.events

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase

/**
 * The history of the weighings of one animal, a screen of its own (opened from "all weighings" of the window of the weighings): at the top the summary
 * (the first and the last weight, how much was gained in all, and the average gain a day, see [Weighings.summary]), and under it every weighing, the
 * latest first, each with a delete button. it follows the list of the cows, so a change shows at once. it gets the id of the animal as its only
 * argument, so it survives a rotation
 */
class WeighingHistoryDialogFragment : DialogFragment() {

    private var viewModel: MyViewModelSupbase? = null

    private val cowId: Int get() = arguments?.getInt(ARG_COW_ID) ?: 0

    private fun cow(): Cow? = viewModel?.weighings?.cowOf(cowId)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setStyle(STYLE_NO_TITLE, 0)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val view = inflater.inflate(R.layout.fragment_weighing_history, container, false)
        val model = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]
        viewModel = model
        view.findViewById<View>(R.id.ibWeighingHistoryClose).setOnClickListener { dismiss() }
        //the list of the cows changes when something is saved here or comes from the server: the screen is drawn again
        model._cowsDetails.observe(viewLifecycleOwner) { refresh(view) }
        refresh(view)
        return view
    }

    //the screen covers the whole display; the window is brown, so the status bar blends with the header
    override fun onStart() {
        super.onStart()
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark)))
        }
    }

    private fun refresh(view: View) {
        val animal = cow()
        if (animal == null) {
            //the animal is not in the list any more (deleted, or the app was started again): there is nothing to show
            view.post { if (isAdded) dismissAllowingStateLoss() }
            return
        }
        view.findViewById<TextView>(R.id.tvWeighingHistoryTitle).text =
            getString(R.string.weighing_history_title, getString(R.string.card_cow_number, CowLabels.cowIdLabel(animal)))
        val all = Weighings.newestFirst(animal.weighings)
        showSummary(view, all)
        view.findViewById<TextView>(R.id.tvWeighingHistoryCount).text = getString(R.string.weighing_all, all.size)
        view.findViewById<View>(R.id.tvWeighingHistoryEmpty).visibility = if (all.isEmpty()) View.VISIBLE else View.GONE
        WeighingRows.fill(view.findViewById(R.id.llWeighingHistoryList), all, all.size) { weighing -> delete(weighing, view) }
    }

    //the four numbers at the top; a gain needs two weighings, and a gain a day needs two different days
    private fun showSummary(view: View, all: List<Weighing>) {
        val summary = Weighings.summary(all)
        val first = all.lastOrNull()
        val last = all.firstOrNull()
        showStat(view, R.id.statFirst, R.string.weighing_stat_first, first?.let { kilograms(Weighings.kgText(it.weightKg)) },
            first?.let { WeighingRows.day(it.weighedAt) })
        showStat(view, R.id.statLast, R.string.weighing_stat_last, last?.let { kilograms(Weighings.kgText(it.weightKg)) },
            last?.let { WeighingRows.day(it.weighedAt) })
        showStat(view, R.id.statGain, R.string.weighing_stat_gain, summary?.let { kilograms(WeighingRows.signed(it.gain)) },
            summary?.takeIf { it.days > 0 }?.let { resources.getQuantityString(R.plurals.weighing_days, it.days.toInt(), it.days.toInt()) })
        val daily = summary?.dailyGain
        showStat(view, R.id.statDaily, R.string.weighing_stat_daily, daily?.let { kilograms(WeighingRows.signedDaily(it)) }, null)
        view.findViewById<View>(R.id.tvWeighingHistoryNeedTwo).visibility = if (daily == null) View.VISIBLE else View.GONE
    }

    private fun kilograms(number: String): String = getString(R.string.weighing_stat_kg, number)

    //one tile of the summary: its name, the number (a dash when it cannot be worked out) and a small line under it (hidden when there is none)
    private fun showStat(view: View, tileId: Int, labelRes: Int, value: String?, note: String?) {
        val tile = view.findViewById<View>(tileId)
        tile.findViewById<TextView>(R.id.tvStatLabel).setText(labelRes)
        tile.findViewById<TextView>(R.id.tvStatValue).text = value ?: NO_VALUE
        val noteView = tile.findViewById<TextView>(R.id.tvStatNote)
        noteView.text = note.orEmpty()
        noteView.visibility = if (note == null) View.INVISIBLE else View.VISIBLE
    }

    private fun delete(weighing: Weighing, view: View) {
        WeighingRows.confirmDelete(requireContext(), weighing) {
            if (viewModel?.weighings?.delete(cowId, weighing) == true) {
                refresh(view)
                //the chip of the card is drawn again
                parentFragmentManager.setFragmentResult(WeighingDialogFragment.resultKey(cowId), Bundle.EMPTY)
            } else {
                Toast.makeText(requireContext(), R.string.cow_save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val ARG_COW_ID = "cowId"
        private const val NO_VALUE = "—"
        const val TAG = "WeighingHistoryDialogFragment"

        fun newInstance(cowId: Int) = WeighingHistoryDialogFragment().apply { arguments = Bundle().apply { putInt(ARG_COW_ID, cowId) } }
    }
}
