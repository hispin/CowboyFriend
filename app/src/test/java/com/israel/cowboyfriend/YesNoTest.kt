package com.israel.cowboyfriend

import com.israel.cowboyfriend.global.YesNo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

//the spoken answer to the question of the voice marking
class YesNoTest {
    @Test
    fun yesWords() {
        assertEquals(true, YesNo.parse("כן"))
        assertEquals(true, YesNo.parse("כן, מאשר"))
        assertEquals(true, YesNo.parse("Yes!"))
        assertEquals(true, YesNo.parse("בסדר גמור"))
    }

    @Test
    fun noWords() {
        assertEquals(false, YesNo.parse("לא"))
        assertEquals(false, YesNo.parse("ביטול"))
        assertEquals(false, YesNo.parse("No."))
    }

    //when in doubt nothing is changed
    @Test
    fun aNoBeatsAYes() {
        assertEquals(false, YesNo.parse("כן לא"))
        assertEquals(false, YesNo.parse("yes no"))
    }

    @Test
    fun otherWordsAreNotAnAnswer() {
        //a long sentence with a yes in it is other talk, not an answer
        assertNull(YesNo.parse("אמרתי לו שכן אבל הוא לא הקשיב לי בכלל"))
        assertNull(YesNo.parse("12 26"))
        assertNull(YesNo.parse(""))
        assertNull(YesNo.parse("מה"))
    }
}
