package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.widget.OdometerSteps
import org.junit.Assert.assertEquals
import org.junit.Test

/** typing a number on the keyboard into the odometer (OdometerSteps.type and backspace): the number of an animal is typed at once */
class OdometerTypingTest {

    //types the digits one after the other, the first one as the first digit after the keyboard opened
    private fun typed(digits: String, digitCount: Int, max: Int, start: Int = 0): Int {
        var number = start
        digits.forEachIndexed { index, c -> number = OdometerSteps.type(number, c - '0', index == 0, digitCount, max) }
        return number
    }

    @Test
    fun typing_123_gives_123_whatever_was_there_before() {
        assertEquals(123, typed("123", 3, 999))
        assertEquals(123, typed("123", 3, 999, start = 777))
    }

    @Test
    fun first_digit_starts_a_new_number() {
        assertEquals(5, typed("5", 3, 999, start = 321))
        assertEquals(52, typed("52", 3, 999, start = 321))
    }

    @Test
    fun a_digit_that_makes_the_number_too_long_is_ignored() {
        assertEquals(1234, typed("1234", 4, 9999))
        assertEquals(123, typed("1234", 3, 999))
        //a sheep has 5 digits
        assertEquals(19878, typed("19878", 5, 99999))
        assertEquals(19878, typed("198789", 5, 99999))
    }

    @Test
    fun a_digit_that_passes_the_highest_value_is_ignored() {
        //a weight of up to 5000 kg with 4 digits
        assertEquals(500, typed("500", 4, 5000))
        assertEquals(500, typed("5001", 4, 5000))
        assertEquals(5000, typed("5000", 4, 5000))
        assertEquals(9, typed("9", 4, 5000))
        assertEquals(99, typed("99", 4, 5000))
        assertEquals(999, typed("999", 4, 5000))
        assertEquals(999, typed("9999", 4, 5000))
    }

    @Test
    fun a_leading_zero_does_not_change_the_number() {
        assertEquals(5, typed("05", 3, 999))
    }

    @Test
    fun backspace_removes_the_last_digit() {
        assertEquals(12, OdometerSteps.backspace(123))
        assertEquals(1, OdometerSteps.backspace(12))
        assertEquals(0, OdometerSteps.backspace(1))
        assertEquals(0, OdometerSteps.backspace(0))
    }
}
