package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.widget.NumberLimit
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** what may be typed into the field of a number (NumberLimit.fits) */
class NumberLimitTest {

    @Test
    fun aNumberUpToTheDigitsAndTheHighestOneFits() {
        assertTrue(NumberLimit.fits("", 5, 99999))
        assertTrue(NumberLimit.fits("90002", 5, 99999))
        assertTrue(NumberLimit.fits("00007", 5, 99999))
        assertTrue(NumberLimit.fits("5000", 4, 5000))
    }

    @Test
    fun aLongerOrHigherNumberAndOtherSignsDoNotFit() {
        assertFalse(NumberLimit.fits("198789", 5, 99999))
        assertFalse(NumberLimit.fits("5001", 4, 5000))
        assertFalse(NumberLimit.fits("251", 3, 250))
        assertFalse(NumberLimit.fits("1.5", 3, 250))
        assertFalse(NumberLimit.fits("-1", 3, 250))
    }
}
