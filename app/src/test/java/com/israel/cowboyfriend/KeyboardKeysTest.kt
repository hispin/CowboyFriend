package com.israel.cowboyfriend

import android.text.InputType
import android.view.inputmethod.EditorInfo
import com.israel.cowboyfriend.UI.helper.KeyboardKeys
import org.junit.Assert.assertEquals
import org.junit.Test

/** the key of the keyboard: "next" or "done", never "new line" */
class KeyboardKeysTest {

    @Test
    fun nextWhileThereIsAnotherFieldAndDoneInTheLast() {
        assertEquals(EditorInfo.IME_ACTION_NEXT, KeyboardKeys.optionsWithKey(EditorInfo.IME_ACTION_DONE, hasNext = true))
        assertEquals(EditorInfo.IME_ACTION_DONE, KeyboardKeys.optionsWithKey(EditorInfo.IME_ACTION_NEXT, hasNext = false))
    }

    @Test
    fun theOtherFlagsStayAndTheKeyIsNotTakenByNewLine() {
        val options = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_FLAG_NO_ENTER_ACTION
        assertEquals(EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE, KeyboardKeys.optionsWithKey(options, hasNext = false))
    }

    @Test
    fun onlyTheLinesOfATextAreTakenOffItsType() {
        val text = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        assertEquals(text, KeyboardKeys.typeWithKey(text or InputType.TYPE_TEXT_FLAG_MULTI_LINE))
        val weight = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        assertEquals(weight, KeyboardKeys.typeWithKey(weight))
        val password = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        assertEquals(password, KeyboardKeys.typeWithKey(password))
    }
}
