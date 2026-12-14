package com.israel.cowboyfriend.UI

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.RecyclerView
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.classes.NumberSearch

/**
 * the search bar at the top of the list of the cows (view_tour_search): typing a number searches while it is typed, the microphone starts the voice
 * search, the "x" ends a search. the result of a voice search is written in place of the field; a tap on it goes to typing. while something is
 * searched no filter is chosen, so the counter of the seen animals is shown here
 */
class TourSearchBar(root: View, private val onTyped: (String) -> Unit, private val onClear: () -> Unit, onMic: () -> Unit) {

    private val field: EditText = root.findViewById(R.id.etSearchNumber)
    private val voiceResult: TextView = root.findViewById(R.id.tvSearchVoice)
    private val counter: TextView = root.findViewById(R.id.tvSearchCount)
    private val clear: View = root.findViewById(R.id.btnSearchClear)
    private val only: TextView = root.findViewById(R.id.tvSearchOnly)

    //true while the code writes into the field, so it is not taken as typing
    private var silent = false
    //true when only the animals with exactly the typed number are shown ("only 2"); typing again shows all that begin with it
    private var exactOnly = false

    init {
        field.doAfterTextChanged {
            if (!silent) {
                exactOnly = false
                onTyped(it?.toString().orEmpty())
            }
        }
        only.setOnClickListener { showExact(!exactOnly) }
        //the "search" key of the keyboard closes it and leaves the exact number (when there is one and also others)
        field.setOnEditorActionListener { _, actionId, _ ->
            (actionId == EditorInfo.IME_ACTION_SEARCH).also {
                if (it) {
                    hideKeyboard()
                    if (only.isVisible && !exactOnly) showExact(true)
                }
            }
        }
        clear.setOnClickListener {
            hideKeyboard()
            onClear()
        }
        voiceResult.setOnClickListener {
            onClear()
            field.requestFocus()
            keyboard()?.showSoftInput(field, InputMethodManager.SHOW_IMPLICIT)
        }
        root.findViewById<View>(R.id.ivVoiceSearch).setOnClickListener {
            hideKeyboard()
            onMic()
        }
        //a finger that scrolls the animals closes the keyboard, so more of them are seen
        val closeOnScroll = object : RecyclerView.OnScrollListener() {
            override fun onScrollStateChanged(recyclerView: RecyclerView, newState: Int) {
                if (newState == RecyclerView.SCROLL_STATE_DRAGGING && field.hasFocus()) hideKeyboard()
            }
        }
        root.findViewById<RecyclerView>(R.id.rcShowCows).addOnScrollListener(closeOnScroll)
        root.findViewById<RecyclerView>(R.id.rcGrid).addOnScrollListener(closeOnScroll)
        hideButtonsWhileTyping(root)
    }

    //while the keyboard of the search is open the two floating buttons would rise above it and cover the card that was found, so they step aside
    private fun hideButtonsWhileTyping(root: View) {
        val buttons = listOf<View>(root.findViewById(R.id.btnViewMode), root.findViewById(R.id.fabAdd))
        root.viewTreeObserver.addOnGlobalLayoutListener {
            val keyboardOpen = ViewCompat.getRootWindowInsets(root)?.isVisible(WindowInsetsCompat.Type.ime()) == true
            val visibility = if (keyboardOpen && field.hasFocus()) View.INVISIBLE else View.VISIBLE
            buttons.forEach { if (it.visibility != visibility) it.visibility = visibility }
        }
    }

    /** shows what is searched: the [typed] digits, or the text of a voice search ([voice]), or nothing */
    fun show(typed: String, voice: String?) {
        if (field.text.toString() != typed) {
            exactOnly = false
            silent = true
            field.setText(typed)
            field.setSelection(field.text.length)
            silent = false
        }
        field.isVisible = voice == null
        voiceResult.isVisible = voice != null
        voiceResult.text = voice
        val searching = typed.isNotEmpty() || voice != null
        clear.isVisible = searching
        if (!searching) counter.isVisible = false
        if (typed.isEmpty()) only.isVisible = false
    }

    /**
     * the animals of [items] that the [typed] number finds, and the button "only 2": it shows when there is an animal with exactly that number and
     * also others that begin with it, and it is dark while only the exact one is shown
     */
    fun <T> find(items: List<T>, typed: String, numberOf: (T) -> Int?): List<T> {
        val found = NumberSearch.find(items, typed, numberOf)
        val exact = NumberSearch.exact(found, typed, numberOf)
        val choice = exact.isNotEmpty() && exact.size < found.size
        only.isVisible = choice
        only.text = only.context.getString(R.string.search_only, NumberSearch.digits(typed))
        only.isSelected = exactOnly
        only.setBackgroundResource(if (exactOnly) R.drawable.shape_ww_menu_label_bg else R.drawable.shape_ww_chip_bg)
        only.setTextColor(ContextCompat.getColor(only.context, if (exactOnly) R.color.ww_brass_light else R.color.ww_saddle_dark))
        return if (choice && exactOnly) exact else found
    }

    //the list is drawn again with only the exact number, or with all that begin with it
    private fun showExact(on: Boolean) {
        exactOnly = on
        onTyped(field.text.toString())
    }

    /** how many of the animals that were found were seen today */
    fun showCount(seen: Int, total: Int) {
        counter.isVisible = true
        counter.text = counter.context.getString(R.string.search_count, seen, total)
        counter.contentDescription = counter.context.getString(R.string.cows_count_seen, seen, total)
    }

    private fun hideKeyboard() {
        keyboard()?.hideSoftInputFromWindow(field.windowToken, 0)
        field.clearFocus()
    }

    private fun keyboard() = field.context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
}
