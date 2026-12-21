package com.israel.cowboyfriend

import com.israel.cowboyfriend.global.BreedList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** what is saved for a breed that is chosen or typed (BreedList) */
class BreedListTest {

    private val list = BreedList(listOf("Unknown", "Dorper", "Other"), listOf("", "דורפר", "אחר"))

    @Test
    fun aBreedOfTheListIsSavedInHebrew() {
        assertNull(list.toSave(0, ""))
        assertEquals("דורפר", list.toSave(1, "left from before"))
        assertEquals(1, list.placeOf(" דורפר "))
        assertEquals(0, list.placeOf(null))
    }

    @Test
    fun otherIsTheNameThatWasTyped() {
        assertEquals("טקסל", list.toSave(2, " טקסל "))
        assertEquals("אחר", list.toSave(2, " "))
        assertEquals("דורפר", list.toSave(2, "dorper"))
    }

    @Test
    fun aBreedThatIsNotInTheListStays() {
        assertEquals(2, list.placeOf("טקסל"))
        assertEquals("טקסל", list.typedOf("טקסל"))
        assertEquals("", list.typedOf("אחר"))
        assertEquals("טקסל", list.toSave(list.placeOf("טקסל"), list.typedOf("טקסל")))
    }
}
