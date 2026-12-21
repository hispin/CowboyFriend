package com.israel.cowboyfriend.UI.ewe

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.events.CowEventDialogs
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.viewmodel.MyViewModelSupbase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * What the full screen forms of the card of a ewe share (a new lambing, a pregnancy check, a treatment): the ewe is already known, the header says from which card it was
 * opened, the day (today at the start), and a line of answers where one is chosen. closing a form comes back to the card
 */
abstract class EweFormDialogFragment : DialogFragment() {

    protected var day = 0L

    protected val eweId: Int get() = requireArguments().getInt(ARG_EWE_ID)

    protected fun model(): MyViewModelSupbase = ViewModelProvider(requireActivity())[MyViewModelSupbase::class.java]

    /** the header and the day: called when the view is made, before the other fields */
    protected fun bindForm(view: View, titleRes: Int, savedInstanceState: Bundle?) {
        day = savedInstanceState?.getLong(STATE_DAY) ?: System.currentTimeMillis()
        bindHeader(view, getString(titleRes))
        bindDate(view.findViewById(R.id.tvEweFormDate))
    }

    /** only the header, for a screen without a day to choose */
    protected fun bindHeader(view: View, title: String) {
        view.findViewById<TextView>(R.id.tvEweFormTitle).text = title
        view.findViewById<TextView>(R.id.tvEweFormSubtitle).text = getString(R.string.lambing_subtitle, requireArguments().getString(ARG_NUMBER).orEmpty())
        view.findViewById<View>(R.id.btnEweFormClose).setOnClickListener { dismiss() }
    }

    /** the animal of the card (a ewe or a lamb), also when the server gave a new lamb its own id while the form is open */
    protected fun animal(): Cow? = model().weighings.cowOf(eweId)

    protected fun ewe(): Mom? = animal() as? Mom

    /** the id of what the form fixes (an event, a treatment or a weighing that is saved), null for a new one */
    protected val itemId: String? get() = arguments?.getString(ARG_ITEM)

    /** the moment of the day in the form: a day that was not changed keeps the exact moment that is [saved], so the order of the day stays */
    protected fun dayMillis(saved: Long? = null): Long {
        val format = SimpleDateFormat("yyyyMMdd", Locale.US)
        if (saved != null && format.format(Date(saved)) == format.format(Date(day))) return saved
        return CowEventDialogs(requireActivity(), model()).dayToMillis(day)
    }

    /** another day was chosen */
    protected open fun onDayChanged() = Unit

    override fun onStart() {
        super.onStart()
        //the whole screen in the color of the header, and the keyboard makes it shorter, so the field that is typed stays in view
        dialog?.window?.apply {
            setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(requireContext(), R.color.ww_saddle_dark)))
            @Suppress("DEPRECATION")
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(STATE_DAY, day)
    }

    //writes the day on its line (set by [bindDate])
    private var showDay = {}

    /** the form itself chooses another day (the day of the birth, for a birth weight) */
    protected fun changeDay(to: Long) {
        day = to
        showDay()
    }

    private fun bindDate(line: TextView) {
        showDay = {
            val text = SimpleDateFormat("dd/MM/yy", Locale.US).format(Date(day))
            line.text = if (DateUtils.isToday(day)) getString(R.string.lambing_today, text) else text
        }
        showDay()
        line.setOnClickListener {
            hideKeyboard()
            CowEventDialogs(requireActivity(), model()).pickDate(R.string.ewe_col_date, day, allowPast = true, allowFuture = false, allowToday = true) {
                day = it
                onDayChanged()
                showDay()
            }
        }
    }

    //a line of answers where one is chosen ([chosen] is its place, -1 for none). with [canClear] a second tap on the chosen one clears it (onPick gets -1)
    protected fun choice(parent: ViewGroup, names: List<String>, chosen: Int, canClear: Boolean = false, onPick: (Int) -> Unit) {
        parent.removeAllViews()
        names.forEachIndexed { index, name ->
            val option = layoutInflater.inflate(R.layout.item_lambing_choice, parent, false) as TextView
            option.text = name
            option.isSelected = index == chosen
            option.setOnClickListener {
                val picked = if (canClear && option.isSelected) -1 else index
                for (i in 0 until parent.childCount) parent.getChildAt(i).isSelected = i == picked
                onPick(picked)
            }
            parent.addView(option)
        }
    }

    /** the milk of a lambing, 1 to 5; a second tap takes the answer off */
    protected fun bindMilk(parent: ViewGroup, chosen: Int?, onPick: (Int?) -> Unit) =
        choice(parent, (1..Calving.MAX_MILK).map { it.toString() }, (chosen ?: 0) - 1, canClear = true) { onPick((it + 1).takeIf { milk -> milk > 0 }) }

    protected fun hideKeyboard() {
        val view = view ?: return
        view.findFocus()?.clearFocus()
        (requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(view.windowToken, 0)
    }

    companion object {
        private const val ARG_ITEM = "item"
        private const val ARG_EWE_ID = "eweId"
        private const val ARG_NUMBER = "number"
        private const val STATE_DAY = "day"
        private const val FORM_TAG = "EweForm"

        /** opens [form] for [ewe] (or a lamb) above this screen; a second quick tap does not open a second one */
        fun Fragment.openEweForm(ewe: Cow, form: EweFormDialogFragment) {
            val id = ewe.id ?: return
            if (childFragmentManager.isStateSaved || childFragmentManager.findFragmentByTag(FORM_TAG) != null) return
            form.forEwe(id, EweName.title(requireContext(), ewe)).showNow(childFragmentManager, FORM_TAG)
        }

        /** the form is about the event, the treatment or the weighing with this id */
        fun <T : EweFormDialogFragment> T.forItem(id: String?): T = apply { arguments = (arguments ?: Bundle()).apply { putString(ARG_ITEM, id) } }

        /** gives the form its ewe; [number] is how its header names the animal ("ewe 12 ’24") */
        fun <T : EweFormDialogFragment> T.forEwe(eweId: Int, number: String): T = apply {
            arguments = (arguments ?: Bundle()).apply {
                putInt(ARG_EWE_ID, eweId)
                putString(ARG_NUMBER, number)
            }
        }
    }
}
