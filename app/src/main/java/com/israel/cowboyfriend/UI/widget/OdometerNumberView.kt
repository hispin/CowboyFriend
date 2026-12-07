package com.israel.cowboyfriend.UI.widget

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Outline
import android.view.ViewOutlineProvider
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.text.InputType
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import com.israel.cowboyfriend.R

/**
 * Odometer style number input (5 digits for the number of an animal, fewer for a weight or a number of calvings). Tap the upper third of a digit to raise it, the lower third to
 * lower it, or drag a digit up / down. Tap the middle of a digit and the number keyboard opens: the number is typed at once, no need to
 * turn digit after digit (the view is its own input of the keyboard, so every screen that has an odometer gets it).
 * [setNumber] updates the digits without firing the callback.
 */
class OdometerNumberView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onNumberChanged: ((Int) -> Unit)? = null

    //number of digit tiles, read from app:digitCount (5 for the number of an animal, 2 for the number of calvings)
    private val digitCount: Int = context.obtainStyledAttributes(attrs, R.styleable.OdometerNumberView).let {
        val count = it.getInt(R.styleable.OdometerNumberView_digitCount, 3)
        it.recycle()
        count.coerceIn(1, 6)
    }
    //highest value: app:maxNumber when it is given (for example 5000 for a weight), otherwise all that the tiles can show: 999 for 3 digits, 99 for 2
    private val maxNumber: Int = context.obtainStyledAttributes(attrs, R.styleable.OdometerNumberView).let {
        val allNines = Math.pow(10.0, digitCount.toDouble()).toInt() - 1
        val max = it.getInt(R.styleable.OdometerNumberView_maxNumber, allNines)
        it.recycle()
        max.coerceIn(1, allNines)
    }
    private val digits = IntArray(digitCount)
    //false until the user (or voice input) sets a value, the digits are drawn faded before that
    private var userTouched = false

    private val density = resources.displayMetrics.density
    //a resource, so an app with longer numbers (the sheep app) has narrower digits
    private val tileW = resources.getDimension(R.dimen.odometer_tile_width)
    private val tileH = 60 * density
    private val gap = 6 * density
    private val pad = 6 * density
    private val tileRadius = 8 * density
    private val frameRadius = 14 * density
    private val dragStep = 24 * density

    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ww_iron)
    }
    private val frameEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * density
        color = 0xFF5A3E1F.toInt()
    }
    private val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    //the vertical gradient of the face of a tile: every tile has the same height and top, so one shader is made once and not at every draw
    private val tileShader = LinearGradient(
        0f, pad, 0f, pad + tileH,
        intArrayOf(0xFFF8EBC0.toInt(), 0xFFE8D08A.toInt(), 0xFFCDAE5E.toInt()),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP
    )
    private val tileEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.2f * density
        color = 0xFF8F7230.toInt()
    }
    private val glossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x55FFFFFF
    }
    private val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 36 * density * resources.configuration.fontScale
        typeface = ResourcesCompat.getFont(context, R.font.frank_ruhl_bold)
    }
    private val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ww_saddle)
        alpha = 130
    }

    private val tileRect = RectF()
    private val arrowPath = Path()

    //tile that received the touch down and the dragged distance not yet converted to steps
    private var activeTile = -1
    private var dragAccum = 0f

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean {
            activeTile = tileAt(e.x)
            dragAccum = 0f
            return activeTile >= 0
        }

        //tap on the upper half of a tile raises the digit, on the lower half lowers it
        //(changed: the middle third of the tile opens the keyboard, the upper third raises and the lower third lowers)
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            if (activeTile < 0) return false
            val inTile = (e.y - pad) / tileH
            when {
                inTile < 1f / 3 -> step(activeTile, 1)
                inTile > 2f / 3 -> step(activeTile, -1)
                else -> openKeyboard()
            }
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
            if (activeTile < 0) return false
            parent?.requestDisallowInterceptTouchEvent(true)
            //dragging up raises the digit, one step per dragStep; the parent is not allowed to scroll meanwhile
            dragAccum += distanceY
            while (dragAccum >= dragStep) {
                step(activeTile, 1)
                dragAccum -= dragStep
            }
            while (dragAccum <= -dragStep) {
                step(activeTile, -1)
                dragAccum += dragStep
            }
            return true
        }
    })

    //true from the moment the keyboard opens until the first typed digit: that digit starts a new number
    private var freshTyping = false

    //the frame is lit (brass) while the keyboard types into the odometer
    private val typingEdgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.5f * density
        color = ContextCompat.getColor(context, R.color.ww_brass_light)
    }

    init {
        isClickable = true
        //rounded outline so the elevation shadow follows the frame shape
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, frameRadius)
            }
        }
    }

    val number: Int
        get() = digits.fold(0) { acc, d -> acc * 10 + d }

    fun setNumber(value: Int?) {
        showDigits((value ?: 0).coerceIn(0, maxNumber))
        userTouched = value != null
        invalidate()
    }

    private fun showDigits(value: Int) {
        var rest = value
        for (i in digitCount - 1 downTo 0) {
            digits[i] = rest % 10
            rest /= 10
        }
    }

    //change one digit (wraps 9 -> 0 and 0 -> 9, never above the highest value, see OdometerSteps) and report the new full number
    private fun step(tile: Int, delta: Int) {
        showDigits(OdometerSteps.step(number, tile, delta, digitCount, maxNumber))
        userTouched = true
        invalidate()
        onNumberChanged?.invoke(number)
    }

    // ----- typing on the number keyboard -----

    //opens the number keyboard. the view takes the focus only now (not before), so a form that has an odometer does not scroll to it when it opens
    private fun openKeyboard() {
        isFocusableInTouchMode = true
        requestFocus()
        freshTyping = true
        invalidate()
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.restartInput(this)
        imm.showSoftInput(this, 0)
    }

    private fun closeKeyboard() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(windowToken, 0)
        clearFocus()
    }

    //a typed digit (the first one starts a new number) or a deleted one; reports the new number like a step does
    private fun typeDigit(digit: Int) {
        showDigits(OdometerSteps.type(number, digit, freshTyping, digitCount, maxNumber))
        freshTyping = false
        afterTyping()
    }

    private fun deleteDigit() {
        showDigits(OdometerSteps.backspace(number))
        freshTyping = false
        afterTyping()
    }

    private fun afterTyping() {
        userTouched = true
        invalidate()
        onNumberChanged?.invoke(number)
    }

    override fun onCheckIsTextEditor() = true

    //the keyboard is a number keyboard; whatever it sends (text, key events or a delete) becomes a digit or a deleted digit, the rest is ignored
    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection {
        outAttrs.inputType = InputType.TYPE_CLASS_NUMBER
        outAttrs.imeOptions = EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_FULLSCREEN
        return object : BaseInputConnection(this, false) {
            override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean {
                text?.filter { it in '0'..'9' }?.forEach { typeDigit(it - '0') }
                return true
            }

            override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean {
                deleteDigit()
                return true
            }

            override fun sendKeyEvent(event: KeyEvent): Boolean {
                if (event.action != KeyEvent.ACTION_DOWN) return true
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DEL -> deleteDigit()
                    KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> closeKeyboard()
                    in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9 -> typeDigit(event.keyCode - KeyEvent.KEYCODE_0)
                }
                return true
            }

            //the "done" key of the keyboard
            override fun performEditorAction(editorAction: Int): Boolean {
                closeKeyboard()
                return true
            }
        }
    }

    //the back key while typing closes the keyboard and puts the lit frame out (and does not close the window of the form)
    override fun onKeyPreIme(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK && isFocused && isFocusableInTouchMode) {
            if (event.action == KeyEvent.ACTION_UP) closeKeyboard()
            return true
        }
        return super.onKeyPreIme(keyCode, event)
    }

    //when the keyboard goes (the focus moves away) the view stops taking the focus, and the lit frame goes out
    override fun onFocusChanged(gainFocus: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(gainFocus, direction, previouslyFocusedRect)
        if (!gainFocus) {
            isFocusableInTouchMode = false
            freshTyping = false
        }
        invalidate()
    }

    //index of the tile under x, or -1 when the touch is on the frame border
    private fun tileAt(x: Float): Int {
        for (i in 0 until digitCount) {
            val left = pad + i * (tileW + gap)
            if (x >= left - gap / 2 && x <= left + tileW + gap / 2) return i
        }
        return -1
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = (pad * 2 + tileW * digitCount + gap * (digitCount - 1)).toInt()
        val h = (pad * 2 + tileH).toInt()
        setMeasuredDimension(resolveSize(w, widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            //keep the ScrollView from taking over while a digit is touched, so dragging changes the digit and not the page
            MotionEvent.ACTION_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> parent?.requestDisallowInterceptTouchEvent(false)
        }
        val handled = gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
        return handled || super.onTouchEvent(event)
    }

    //kept for accessibility: a view that handles touches has to override performClick
    @Suppress("RedundantOverride")
    override fun performClick(): Boolean = super.performClick()

    override fun onDraw(canvas: Canvas) {
        tileRect.set(0f, 0f, width.toFloat(), height.toFloat())
        tileRect.inset(frameEdgePaint.strokeWidth / 2, frameEdgePaint.strokeWidth / 2)
        canvas.drawRoundRect(tileRect, frameRadius, frameRadius, framePaint)
        canvas.drawRoundRect(tileRect, frameRadius, frameRadius, frameEdgePaint)
        //typing mode: the frame is lit
        if (isFocused && isFocusableInTouchMode) canvas.drawRoundRect(tileRect, frameRadius, frameRadius, typingEdgePaint)

        digitPaint.color = ContextCompat.getColor(context, R.color.ww_iron)
        digitPaint.alpha = if (userTouched) 255 else 110

        for (i in 0 until digitCount) {
            val left = pad + i * (tileW + gap)
            tileRect.set(left, pad, left + tileW, pad + tileH)

            //vertical gradient of the tile face
            tilePaint.shader = tileShader
            canvas.drawRoundRect(tileRect, tileRadius, tileRadius, tilePaint)

            //lighter gloss on the upper part of the tile for the 3D look
            canvas.save()
            canvas.clipRect(tileRect.left, tileRect.top, tileRect.right, tileRect.top + tileH * 0.42f)
            canvas.drawRoundRect(tileRect, tileRadius, tileRadius, glossPaint)
            canvas.restore()

            canvas.drawRoundRect(tileRect, tileRadius, tileRadius, tileEdgePaint)

            val baseline = tileRect.centerY() - (digitPaint.descent() + digitPaint.ascent()) / 2
            canvas.drawText(digits[i].toString(), tileRect.centerX(), baseline, digitPaint)

            drawArrow(canvas, tileRect.centerX(), tileRect.top + 5 * density, up = true)
            drawArrow(canvas, tileRect.centerX(), tileRect.bottom - 5 * density, up = false)
        }
    }

    private fun drawArrow(canvas: Canvas, cx: Float, cy: Float, up: Boolean) {
        val half = 4 * density
        val h = 3.2f * density
        arrowPath.reset()
        if (up) {
            arrowPath.moveTo(cx - half, cy + h / 2)
            arrowPath.lineTo(cx + half, cy + h / 2)
            arrowPath.lineTo(cx, cy - h / 2)
        } else {
            arrowPath.moveTo(cx - half, cy - h / 2)
            arrowPath.lineTo(cx + half, cy - h / 2)
            arrowPath.lineTo(cx, cy + h / 2)
        }
        arrowPath.close()
        canvas.drawPath(arrowPath, arrowPaint)
    }

}
