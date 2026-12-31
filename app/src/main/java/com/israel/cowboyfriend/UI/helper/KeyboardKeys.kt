package com.israel.cowboyfriend.UI.helper

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.core.view.children
import androidx.core.view.doOnAttach
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentManager
import com.israel.cowboyfriend.R
import com.israel.cowboyfriend.UI.widget.NumberField

/**
 * The key at the corner of the keyboard, the same in every screen: "next" while there is another field after this one, and "done" (closes the keyboard) in
 * the last. it is decided when a field gets the focus, so a field that is shown only sometimes ("other") counts only while it is seen.
 * the fragments are followed from the activity ([followFragments]); a window that is a plain Dialog calls [follow] for its content
 */
object KeyboardKeys {

    /** every fragment of [activity], now and later, also the ones that are inside another fragment */
    fun followFragments(activity: FragmentActivity) {
        activity.supportFragmentManager.registerFragmentLifecycleCallbacks(object : FragmentManager.FragmentLifecycleCallbacks() {
            override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
                follow(v)
            }
        }, true)
    }

    /** sets the key of the fields inside [root], and returns it */
    fun <T : View> follow(root: T): T {
        root.doOnAttach {
            //a field that took the focus before the window was shown
            (root.findFocus() as? EditText)?.let { setKey(root, it) }
            root.viewTreeObserver.addOnGlobalFocusChangeListener { _, focused ->
                if (focused is EditText && isInside(root, focused)) setKey(root, focused)
            }
        }
        return root
    }

    /** a field whose "done" does something of its own (a search that adds what was found): [action] returns true when the keyboard stays open for more */
    fun ownDone(field: EditText, action: () -> Boolean) {
        field.setTag(R.id.keyboard_own_key, true)
        field.setOnEditorActionListener { _, _, _ ->
            if (!action()) close(field)
            true
        }
    }

    private fun setKey(root: View, field: EditText) {
        val own = field.getTag(R.id.keyboard_own_key) != null
        //(the raw type changes only the keyboard: a long text still wraps to more lines)
        field.setRawInputType(typeWithKey(field.inputType))
        field.imeOptions = optionsWithKey(field.imeOptions, hasNext = !own && nextOf(root, field) != null)
        if (own) return
        field.setOnEditorActionListener { _, _, _ ->
            //looked for again: a field may have been shown or hidden since
            val next = nextOf(root, field)
            if (next == null) close(field) else open(next)
            true
        }
    }

    /** the keyboard of a field of several lines has "new line" in place of the key, so it is asked for as for a field of one line */
    fun typeWithKey(type: Int): Int =
        if (type and InputType.TYPE_MASK_CLASS == InputType.TYPE_CLASS_TEXT) type and InputType.TYPE_TEXT_FLAG_MULTI_LINE.inv() else type

    /** [options] of a field with "next" or "done", its other flags stay */
    fun optionsWithKey(options: Int, hasNext: Boolean): Int {
        val flags = options and (EditorInfo.IME_MASK_ACTION or EditorInfo.IME_FLAG_NO_ENTER_ACTION).inv()
        return flags or if (hasNext) EditorInfo.IME_ACTION_NEXT else EditorInfo.IME_ACTION_DONE
    }

    //the field after [field] on the screen, that can be typed in now
    private fun nextOf(root: View, field: EditText): EditText? {
        val fields = ArrayList<EditText>()
        collect(root, fields)
        return fields.getOrNull(fields.indexOf(field) + 1)?.takeIf { field in fields }
    }

    private fun collect(view: View, fields: MutableList<EditText>) {
        if (!view.isVisible) return
        //(a NumberField can be focused only while it is typed in, see there)
        if (view is EditText) {
            if (view.isEnabled && (view is NumberField || view.isFocusable)) fields.add(view)
        } else if (view is ViewGroup) {
            view.children.forEach { collect(it, fields) }
        }
    }

    private fun open(field: EditText) {
        if (field is NumberField) return field.openKeyboard()
        field.requestFocus()
        field.setSelection(field.text.length)
    }

    private fun close(field: EditText) {
        if (field is NumberField) return field.closeKeyboard()
        (field.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(field.windowToken, 0)
    }

    private fun isInside(root: View, view: View): Boolean = generateSequence(view) { it.parent as? View }.any { it === root }
}
