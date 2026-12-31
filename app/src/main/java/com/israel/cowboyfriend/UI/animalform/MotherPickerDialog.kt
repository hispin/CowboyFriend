package com.israel.cowboyfriend.UI.animalform

import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.MotherSearch
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.DialogSizing
import com.israel.cowboyfriend.global.VoiceNumbers

/**
 * The window that chooses the mother of a new calf, when the screen of the calving is opened from the button of the list (from the card of a mother
 * she is already known). it offers "unknown" first (a calf whose mother nobody saw is recorded with "unknown"), then the mothers that match the digits
 * that were typed or the number that was said (the list is made by [MotherSearch]). [onPicked] gets the mother, or null for "unknown"; [onCancel] is
 * called when the window is closed without a choice.
 */
class MotherPickerDialog(
    private val fragment: Fragment,
    private val mothers: List<Cow>,
    private val voice: VoiceController,
    private val onPicked: (Cow?) -> Unit,
    private val onCancel: () -> Unit
) {

    private var dialog: Dialog? = null
    private var chosen = false
    private val adapter = MotherAdapter()
    private var tvEmpty: TextView? = null

    fun show() {
        val context = fragment.requireContext()
        val content = com.israel.cowboyfriend.UI.helper.KeyboardKeys.follow(LayoutInflater.from(context).inflate(R.layout.dialog_mother_picker, null, false))
        tvEmpty = content.findViewById(R.id.tvMotherPickEmpty)
        val search = content.findViewById<EditText>(R.id.etMotherPickSearch)
        content.findViewById<RecyclerView>(R.id.rcMotherPick).apply {
            layoutManager = LinearLayoutManager(context)
            adapter = this@MotherPickerDialog.adapter
        }
        showMatches(MotherSearch.filter(mothers, ""))

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) = showMatches(MotherSearch.filter(mothers, s?.toString().orEmpty()))
        })

        val window = Dialog(context).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(content)
            window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            DialogSizing.apply(this, 0.94f)
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            window?.setDimAmount(0.55f)
            //a tap outside, the back button and the cancel button all end the same way
            setOnDismissListener { if (!chosen) onCancel() }
        }
        dialog = window

        content.findViewById<View>(R.id.btnMotherUnknown).setOnClickListener { pick(null) }
        content.findViewById<View>(R.id.btnMotherPickCancel).setOnClickListener { window.dismiss() }
        //the voice: the number of the mother and, after a pause, the last two digits of the year of her birth, and the word "end"
        content.findViewById<View>(R.id.ivMotherPickMic).setOnClickListener {
            voice.listen(
                fragment.getString(R.string.voice_prompt_mom_number),
                listOf("סוף", "end", "אנד"),
                onText = { text -> onSpoken(text, search) },
                onFailed = { heard -> if (!heard.isNullOrBlank()) voice.speakMessage(fragment.getString(R.string.mom_number_not_found)) }
            )
        }
        window.show()
    }

    //a mother number was said: one cow with it is chosen, several are shown to choose from, none is an error
    private fun onSpoken(text: String, search: EditText) {
        val query = VoiceNumbers.parseCowQueries(text).firstOrNull()
        if (query == null) {
            voice.speakMessage(fragment.getString(R.string.mom_number_not_found))
            return
        }
        val matches = MotherSearch.byVoice(mothers, query.number, query.year)
        when {
            matches.size == 1 -> pick(matches[0])
            matches.isEmpty() -> voice.speakMessage(fragment.getString(R.string.mom_number_not_found))
            else -> {
                //several cows have this number (of different years): the list shows them
                voice.speakMessage(fragment.getString(R.string.mom_number_several))
                search.setText(query.number.toString())
            }
        }
    }

    private fun pick(mother: Cow?) {
        chosen = true
        dialog?.dismiss()
        onPicked(mother)
    }

    private fun showMatches(matches: List<Cow>) {
        adapter.submit(matches)
        tvEmpty?.visibility = if (matches.isEmpty()) View.VISIBLE else View.GONE
    }

    //the list of the mothers: one row for each, a tap chooses her
    private inner class MotherAdapter : RecyclerView.Adapter<MotherAdapter.Holder>() {
        private var rows: List<Cow> = emptyList()

        @android.annotation.SuppressLint("NotifyDataSetChanged")
        fun submit(list: List<Cow>) {
            rows = list
            notifyDataSetChanged()
        }

        inner class Holder(val label: TextView) : RecyclerView.ViewHolder(label)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.item_mother_pick, parent, false) as TextView)

        override fun getItemCount(): Int = rows.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val mother = rows[position]
            val context = holder.label.context
            //"12 ’24" is the number and the year of the birth; the type of the animal is after it
            val name = CowLabels.cowIdLabel(context, mother)
            holder.label.text = context.getString(R.string.event_row_on_day, name, CowLabels.typeLabel(context, mother.cowType))
            holder.label.setOnClickListener { pick(mother) }
        }
    }
}
