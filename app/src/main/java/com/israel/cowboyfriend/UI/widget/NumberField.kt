package com.israel.cowboyfriend.UI.widget

import android.content.Context
import android.graphics.Rect
import android.text.InputFilter
import android.text.InputType
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import androidx.core.widget.doAfterTextChanged
import com.israel.cowboyfriend.R
import kotlin.math.roundToInt

/**
 * A field for a number (the number of an animal, a weight, a number of calvings): a plate in an iron frame, and a tap opens the number keyboard.
 * it took the place of the wheels of digits, which were slow to turn. [setNumber] shows a number without firing [onNumberChanged]
 * (the voice writes through it). app:digitCount is the longest number and gives the width, app:maxNumber the highest one
 */
class NumberField @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = androidx.appcompat.R.attr.editTextStyle
) : AppCompatEditText(context, attrs, defStyleAttr) {

    var onNumberChanged: ((Int) -> Unit)? = null

    private val digitCount: Int
    private val maxNumber: Int
    //true while the code writes the text and while a change of the user is reported, so the two do not answer each other
    private var silent = false

    /** the number in the field, 0 when it is empty */
    val number: Int
        get() = text?.toString()?.toIntOrNull() ?: 0

    init {
        val values = context.obtainStyledAttributes(attrs, R.styleable.NumberField)
        digitCount = values.getInt(R.styleable.NumberField_digitCount, 3).coerceIn(1, 6)
        val allNines = Math.pow(10.0, digitCount.toDouble()).toInt() - 1
        maxNumber = values.getInt(R.styleable.NumberField_maxNumber, allNines).coerceIn(1, allNines)
        values.recycle()

        //the look: the iron frame and the gold plate, with big dark digits
        setBackgroundResource(R.drawable.bg_number_field)
        setPadding(dp(SIDE_DP), 0, dp(SIDE_DP), 0)
        gravity = Gravity.CENTER
        includeFontPadding = false
        textDirection = TEXT_DIRECTION_LTR
        typeface = ResourcesCompat.getFont(context, R.font.frank_ruhl_bold)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, TEXT_SP)
        val ink = ContextCompat.getColor(context, R.color.ww_iron)
        setTextColor(ink)
        setHintTextColor(ColorUtils.setAlphaComponent(ink, HINT_ALPHA))
        hint = EMPTY_HINT
        //wider for a longer number, so the field of the number of an animal is wider than the one of the calvings
        val digitWidth = resources.getDimensionPixelSize(R.dimen.number_field_digit_width)
        minWidth = dp(SIDE_DP) * 2 + digitWidth * digitCount
        minHeight = dp(HEIGHT_DP)

        //the number keyboard, only digits, never longer than the field and never above the highest number
        inputType = InputType.TYPE_CLASS_NUMBER
        imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        filters = arrayOf(InputFilter { source, start, end, dest, dstart, dend ->
            val next = dest.substring(0, dstart) + source.subSequence(start, end) + dest.substring(dend)
            if (NumberLimit.fits(next, digitCount, maxNumber)) null else dest.subSequence(dstart, dend)
        })
        //a tap marks the whole number, so typing starts a new one
        setSelectAllOnFocus(true)
        //the screen fills the field itself (a restored text would be reported as a change of the user)
        isSaveEnabled = false
        //takes the focus only by a tap, so a form does not jump to it and open the keyboard when it opens
        isFocusableInTouchMode = false
        setOnClickListener { openKeyboard() }
        setOnEditorActionListener { _, _, _ ->
            closeKeyboard()
            true
        }
        doAfterTextChanged {
            if (!silent) {
                silent = true
                onNumberChanged?.invoke(number)
                silent = false
            }
        }
    }

    /** shows [value] (null: an empty field) */
    fun setNumber(value: Int?) {
        if (silent) return
        val shown = value?.coerceIn(0, maxNumber)?.toString().orEmpty()
        if (shown == text?.toString()) return
        silent = true
        setText(shown)
        silent = false
    }

    /** the same as a tap; also for "next" of the field before it (KeyboardKeys) */
    fun openKeyboard() {
        isFocusableInTouchMode = true
        requestFocus()
        selectAll()
        keyboard().showSoftInput(this, 0)
    }

    fun closeKeyboard() {
        keyboard().hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    //the back key while typing closes the keyboard (and does not close the window of the form)
    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && isFocused) {
            if (event.action == KeyEvent.ACTION_UP) closeKeyboard()
            return true
        }
        return super.onKeyPreIme(keyCode, event)
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        if (!focused) isFocusableInTouchMode = false
    }

    private fun keyboard() = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val SIDE_DP = 18
        const val HEIGHT_DP = 72
        const val TEXT_SP = 36f
        const val HINT_ALPHA = 90
        const val EMPTY_HINT = "—"
    }
}
