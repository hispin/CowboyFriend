package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.viewmodel.MotherNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

//the links between the mothers and the calves of a list (MotherNames, split out of the view model)
class MotherNamesTest {

    private val born2023 = 1_690_000_000_000L
    private val born2026 = 1_790_000_000_000L

    private fun animal(id: Int, number: Int, type: String, momNumber: Int? = null, born: Long? = null, momId: Int? = null): Cow {
        val cow = Cow.create(number, momNumber, null, null, "a@b.c", null, null, null, null, null, type, null, null)
        cow.id = id
        cow.created_at = born
        cow.momId = momId
        return cow
    }

    @Test
    fun aCalfIsNamedByItsMotherFoundById() {
        val mom = animal(1, 12, "פרה", born = born2023)
        val calf = animal(2, 90, "עגל", momNumber = 12, born = born2026, momId = 1)
        MotherNames.apply(listOf(mom, calf))
        assertEquals(CowLabels.momLabel(12, born2023), calf.momLabel)
    }

    @Test
    fun aCalfWithOnlyTheMotherNumberFindsTheOneCowOfThatNumber() {
        val mom = animal(1, 12, "פרה", born = born2023)
        val calf = animal(2, 90, "עגל", momNumber = 12, born = born2026)
        MotherNames.apply(listOf(mom, calf))
        assertEquals(CowLabels.momLabel(12, born2023), calf.momLabel)
        assertEquals(mom, MotherNames.momOf(calf, listOf(mom, calf)))
    }

    @Test
    fun twoCowsWithTheMotherNumberLeaveOnlyTheNumber() {
        val older = animal(1, 12, "פרה", born = born2023)
        val sameYear = animal(3, 12, "פרה", born = born2023 + 1)
        val calf = animal(2, 90, "עגל", momNumber = 12, born = born2026)
        MotherNames.apply(listOf(older, sameYear, calf))
        assertEquals("12", calf.momLabel)
        assertNull(MotherNames.momOf(calf, listOf(older, sameYear, calf)))
    }

    @Test
    fun theMotherOfACalfThatIsNotWeanedIsNursing() {
        val mom = animal(1, 12, "פרה", born = born2023)
        val calf = animal(2, 90, "עגל", momNumber = 12, born = born2026, momId = 1)
        MotherNames.apply(listOf(mom, calf))
        assertTrue(mom.isNursing)
        assertEquals(1, mom.nursingCalves.size)
        assertEquals(2, mom.nursingCalves[0].first)
        assertFalse(calf.isNursing)
    }

    @Test
    fun theMotherOfAWeanedCalfIsNotNursing() {
        val mom = animal(1, 12, "פרה", born = born2023)
        val calf = animal(2, 90, "עגל", momNumber = 12, born = born2026, momId = 1) as Calf
        calf.weanedAt = born2026 + 1
        MotherNames.apply(listOf(mom, calf))
        assertFalse(mom.isNursing)
        assertTrue(mom.nursingCalves.isEmpty())
    }

    @Test
    fun theMarksAreWorkedOutAgainEveryTime() {
        val mom = animal(1, 12, "פרה", born = born2023)
        mom.isNursing = true
        mom.momNotSeen = true
        MotherNames.apply(listOf(mom))
        assertFalse(mom.isNursing)
        assertFalse(mom.momNotSeen)
    }
}
