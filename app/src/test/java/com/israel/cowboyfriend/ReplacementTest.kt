package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Replacement
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

//who can be a replacement heifer: a female calf that is not weaned
class ReplacementTest {

    private fun animal(type: String, sex: String): Cow {
        val cow = Cow.create(12, null, sex, null, "a@b.c", null, null, null, null, null, type, null, null)
        cow.id = 7
        cow.candidate = true
        return cow
    }

    @Test
    fun onlyAFemaleCalfThatIsNotWeaned() {
        assertTrue(Replacement.isCandidate(animal("עגל", "נקבה")))
        assertFalse(Replacement.isCandidate(animal("עגל", "זכר")))
        assertFalse(Replacement.isCandidate(animal("עגלת גידול", "נקבה")))
        assertFalse(Replacement.isCandidate(animal("עגל", "נקבה").apply { weanedAt = 1000L }))
        assertFalse(Replacement.isCandidate(animal("עגל", "נקבה").apply { isCorpse = true }))
        assertFalse(Replacement.isCandidate(animal("עגל", "נקבה").apply { candidate = false }))
    }
}
