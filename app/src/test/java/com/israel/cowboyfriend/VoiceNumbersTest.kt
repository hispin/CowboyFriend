package com.israel.cowboyfriend

import com.israel.cowboyfriend.global.CowQuery
import com.israel.cowboyfriend.global.VoiceNumbers
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * the spoken search grammar of the cattle tour screen: number, optional year of birth, "comma" between cows
 */
class VoiceNumbersTest {

    @Test
    fun numberAndYear_isOneCowWithYear() {
        assertEquals(listOf(CowQuery(2, 26)), VoiceNumbers.parseCowQueries("2 26"))
    }

    @Test
    fun numberWithoutYear_isOneCowAnyYear() {
        assertEquals(listOf(CowQuery(7, null)), VoiceNumbers.parseCowQueries("7"))
    }

    @Test
    fun commaSeparatesCows() {
        assertEquals(
            listOf(CowQuery(2, 26), CowQuery(7, null), CowQuery(15, 24)),
            VoiceNumbers.parseCowQueries("2 26 פסיק 7 פסיק 15 24")
        )
    }

    @Test
    fun englishCommaAndCharacterComma() {
        assertEquals(listOf(CowQuery(3, null), CowQuery(4, 25)), VoiceNumbers.parseCowQueries("3 comma 4 25"))
        assertEquals(listOf(CowQuery(3, null), CowQuery(4, 25)), VoiceNumbers.parseCowQueries("3, 4 25"))
    }


    //the recognizer often writes "2 ... 26" as a time or a decimal number ("2:26", "2.26"), the digits still give the cow and the year
    @Test
    fun timeOrDecimalWrittenByTheRecognizer() {
        assertEquals(listOf(CowQuery(2, 26)), VoiceNumbers.parseCowQueries("2:26"))
        assertEquals(listOf(CowQuery(2, 26), CowQuery(7, null)), VoiceNumbers.parseCowQueries("2.26, 7"))
    }
    @Test
    fun fourDigitYear_isShortened() {
        assertEquals(listOf(CowQuery(2, 26)), VoiceNumbers.parseCowQueries("2 2026"))
    }

    //a number said digit after digit, as words or as digits, is one number
    @Test
    fun digitAfterDigit_isOneNumber() {
        assertEquals(listOf(CowQuery(523, null)), VoiceNumbers.parseCowQueries("5 2 3"))
        assertEquals(listOf(CowQuery(523, null)), VoiceNumbers.parseCowQueries("חמש שתיים שלוש"))
        assertEquals(listOf(CowQuery(523, null)), VoiceNumbers.parseCowQueries("5-2-3"))
        assertEquals(listOf(CowQuery(90002, null)), VoiceNumbers.parseCowQueries("תשע אפס אפס אפס שתיים"))
    }

    @Test
    fun digitAfterDigit_withYearAndCommas() {
        assertEquals(listOf(CowQuery(523, 26)), VoiceNumbers.parseCowQueries("5 2 3 26"))
        assertEquals(listOf(CowQuery(523, 26)), VoiceNumbers.parseCowQueries("523 2 6"))
        assertEquals(listOf(CowQuery(52, null), CowQuery(7, 26)), VoiceNumbers.parseCowQueries("5 2 פסיק 7 26"))
        //another word ends the number that is being said
        assertEquals(listOf(CowQuery(5, 2)), VoiceNumbers.parseCowQueries("5 שנה 2"))
    }

    @Test
    fun hebrewNumberWords() {
        assertEquals(listOf(CowQuery(4, null), CowQuery(7, null)), VoiceNumbers.parseCowQueries("ארבע פסיק ושבע"))
    }

    //the English recognizer may write a spoken number as a word (English app language)
    @Test
    fun englishNumberWords() {
        assertEquals(listOf(CowQuery(4, null), CowQuery(7, null)), VoiceNumbers.parseCowQueries("Four comma seven"))
        assertEquals("3", VoiceNumbers.extractNumber("number three"))
        assertEquals(listOf(12, 7), VoiceNumbers.extractNumbers("12 seven"))
        //ordinary words like "to" and "for" are not numbers
        assertEquals(emptyList<CowQuery>(), VoiceNumbers.parseCowQueries("going to look for cows"))
    }

    //a weight of a thousand or more may be written with a comma
    @Test
    fun commaOfThousandsIsOneNumber() {
        assertEquals("1200", VoiceNumbers.extractNumber("1,200"))
        assertEquals("1200", VoiceNumbers.extractNumber("משקל 1,200 קילו"))
        assertEquals("12", VoiceNumbers.extractNumber("12, 7"))
    }

    //a number said digit after digit (the recognizer may write the digits as words): the digits are joined into one number
    @Test
    fun numberSaidDigitByDigit() {
        assertEquals("123", VoiceNumbers.extractNumber("אחת שתיים שלוש"))
        assertEquals("123", VoiceNumbers.extractNumber("1 2 3"))
        assertEquals("123", VoiceNumbers.extractNumber("123"))
        assertEquals("123", VoiceNumbers.extractNumber("מספר אחת שתיים ושלוש"))
        //words and digits mixed
        assertEquals("123", VoiceNumbers.extractNumber("אחת 2 שלוש"))
        assertEquals("123", VoiceNumbers.extractNumber("one two three"))
        //a zero is a digit: "ארבע אפס" = 40
        assertEquals("40", VoiceNumbers.extractNumber("ארבע אפס"))
        assertEquals("19878", VoiceNumbers.extractNumber("אחת תשע שמונה שבע שמונה"))
        //a word after the number ends it
        assertEquals("45", VoiceNumbers.extractNumber("ארבע חמש קילו"))
        //a comma between numbers separates them: the first one is the answer
        assertEquals("12", VoiceNumbers.extractNumber("12, 7"))
    }

    //a number of 5 digits (the sheep): the recognizer may write direction marks or dashes or dots between the digits, and it is still one number
    @Test
    fun aDictatedNumberTakesEveryDigitUntilTheEnd() {
        assertEquals("90002", VoiceNumbers.extractSpokenNumber("תשע אפס אפס אפס שתיים"))
        //several sentences, punctuation and other words between the digits
        assertEquals("90002", VoiceNumbers.extractSpokenNumber("מספר תשע אפס, אפס. אה אפס שתיים"))
        assertEquals("90002", VoiceNumbers.extractSpokenNumber("90 0 אפס 2."))
        assertEquals("90002", VoiceNumbers.extractSpokenNumber("90,002"))
        assertEquals("13", VoiceNumbers.extractSpokenNumber("שלוש עשרה"))
        assertEquals(null, VoiceNumbers.extractSpokenNumber("שלום לכולם"))
    }

    @Test
    fun fiveDigitsWrittenInTheWaysOfARecognizer() {
        assertEquals("90002", VoiceNumbers.extractNumber("תשע אפס אפס אפס שתיים"))
        assertEquals("90002", VoiceNumbers.extractNumber("9 0 0 0 2"))
        assertEquals("90002", VoiceNumbers.extractNumber("90,002"))
        //direction marks around each digit or around the whole number
        val rlm = 0x200F.toChar()
        assertEquals("90002", VoiceNumbers.extractNumber("9 0 0 0 2".split(" ").joinToString(" ") { "$rlm$it$rlm" }))
        assertEquals("90002", VoiceNumbers.extractNumber("${rlm}90002$rlm"))
        //digits joined by dashes or dots
        assertEquals("90002", VoiceNumbers.extractNumber("9-0-0-0-2"))
        assertEquals("90002", VoiceNumbers.extractNumber("90-002"))
        assertEquals("90002", VoiceNumbers.extractNumber("9.0.0.0.2"))
        //one dot between two digits is not joined (a decimal point): the number ends there as before
        assertEquals("1", VoiceNumbers.extractNumber("1.5 קילו"))
        assertEquals("6", VoiceNumbers.extractNumber("ששה"))
    }

    //a digit and "עשר" is a teen, and "עשר" alone is 10
    @Test
    fun teensAndTen() {
        assertEquals("13", VoiceNumbers.extractNumber("שלוש עשרה"))
        assertEquals("11", VoiceNumbers.extractNumber("אחד עשר"))
        assertEquals("10", VoiceNumbers.extractNumber("עשר"))
        assertEquals("10", VoiceNumbers.extractNumber("אחד אפס"))
    }

    @Test
    fun noiseWordsAndEmptyGroupsAreIgnored() {
        assertEquals(listOf(CowQuery(5, null)), VoiceNumbers.parseCowQueries("פסיק פרה 5 פסיק פסיק"))
        assertEquals(emptyList<CowQuery>(), VoiceNumbers.parseCowQueries("שלום עולם"))
    }

    @Test
    fun labelOfAQuery() {
        assertEquals("2/26", CowQuery(2, 26).label())
        assertEquals("7", CowQuery(7, null).label())
        assertEquals("3/05", CowQuery(3, 5).label())
    }
}
