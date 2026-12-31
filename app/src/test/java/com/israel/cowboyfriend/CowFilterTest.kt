package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.UI.FilterGroup
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

//the filters of the bar of the cattle tour (all, groups, calves / cows / bulls with their menus)
class CowFilterTest {

    private fun animal(type: String): Cow {
        val cow = Cow.create(12, null, null, null, "a@b.c", null, null, null, null, null, type, null, null)
        cow.id = 7
        return cow
    }

    private fun shownBy(cow: Cow): List<CowFilter> = CowFilter.entries.filter { it.group != null && it != CowFilter.ALL && it !in CowFilter.WHOLE_SEGMENTS && it !in CowFilter.CALVES_BY_SEX && it.matches(cow) }

    @Test
    fun theMenuOfTheCalvesHasACalfAndABreedingCalf() {
        assertEquals(listOf(CowFilter.CALF, CowFilter.BREEDING_CALF), CowFilter.optionsOf(FilterGroup.CALVES))
        assertEquals(listOf(CowFilter.CALF), shownBy(animal("עגל")))
        assertEquals(listOf(CowFilter.BREEDING_CALF), shownBy(animal("עגל רביה")))
    }

    @Test
    fun theCalvesCanBeApartByTheirSex() {
        assertEquals(
            listOf(CowFilter.CALF_MALE, CowFilter.CALF_FEMALE, CowFilter.BREEDING_CALF),
            CowFilter.menuOf(FilterGroup.CALVES, true, true, 0, CowFilter.ALL)
        )
        val male = animal("עגל").apply { gender = "זכר" }
        val female = animal("עגל").apply { gender = "נקבה" }
        assertEquals(listOf(CowFilter.CALF_MALE), CowFilter.CALVES_BY_SEX.filter { it.matches(male) })
        assertEquals(listOf(CowFilter.CALF_FEMALE), CowFilter.CALVES_BY_SEX.filter { it.matches(female) })
        assertTrue(CowFilter.CALVES_BY_SEX.none { it.matches(animal("עגל")) })
    }

    @Test
    fun theSteersCanBeLeftOutWhileThereAreNone() {
        val bulls = listOf(CowFilter.BULL, CowFilter.STEER)
        assertEquals(listOf(CowFilter.BULL), CowFilter.menuOf(FilterGroup.BULLS, false, true, 0, CowFilter.ALL))
        assertEquals(bulls, CowFilter.menuOf(FilterGroup.BULLS, false, true, 2, CowFilter.ALL))
        assertEquals(bulls, CowFilter.menuOf(FilterGroup.BULLS, false, true, 0, CowFilter.STEER))
        assertEquals(bulls, CowFilter.menuOf(FilterGroup.BULLS, false, false, 0, CowFilter.ALL))
    }

    @Test
    fun theMenuOfTheCowsHasTheKindsAndThenThePregnancyChecks() {
        assertEquals(
            listOf(
                CowFilter.NURSING, CowFilter.PREGNANT, CowFilter.HEIFER, CowFilter.FIRST_COW, CowFilter.EMPTY_COW,
                //by the pregnancy check
                CowFilter.CHECK_PREGNANT, CowFilter.CHECK_EMPTY, CowFilter.CHECK_UNCLEAR, CowFilter.NOT_CHECKED
            ),
            CowFilter.optionsOf(FilterGroup.COWS)
        )
    }

    @Test
    fun theMenuOfTheBullsHasABullAndASteer() {
        assertEquals(listOf(CowFilter.BULL, CowFilter.STEER), CowFilter.optionsOf(FilterGroup.BULLS))
        assertEquals(listOf(CowFilter.BULL), shownBy(animal("פר")))
        assertEquals(listOf(CowFilter.STEER), shownBy(animal("שור")))
    }

    @Test
    fun heifersAndFirstCowsAreByTheirStage() {
        //a female that was not checked is also among the not checked
        assertEquals(listOf(CowFilter.HEIFER, CowFilter.NOT_CHECKED), shownBy(animal("עגלת גידול")))
        assertEquals(listOf(CowFilter.FIRST_COW, CowFilter.NOT_CHECKED), shownBy(animal("מבכירה")))
    }

    //every animal is in exactly one whole segment, whatever its kind in it
    @Test
    fun aWholeSegmentHasAllItsKinds() {
        val whole = mapOf(
            CowFilter.ALL_CALVES to listOf("עגל", "עגל רביה"), CowFilter.ALL_COWS to listOf("עגלת גידול", "מבכירה", "פרה"), CowFilter.ALL_BULLS to listOf("פר", "שור")
        )
        for ((filter, types) in whole) types.forEach { type -> assertEquals(listOf(filter), CowFilter.WHOLE_SEGMENTS.filter { it.matches(animal(type)) }) }
    }

    @Test
    fun aCowThatIsNeitherPregnantNorNursingIsEmpty() {
        val cow = animal("פרה")
        assertTrue(CowFilter.EMPTY_COW.matches(cow))
        assertFalse(CowFilter.PREGNANT.matches(cow))
        cow.isNursing = true
        assertFalse(CowFilter.EMPTY_COW.matches(cow))
        assertTrue(CowFilter.NURSING.matches(cow))
    }

    @Test
    fun aPregnantCowIsPregnantAndNotEmpty() {
        val cow = animal("פרה") as Mom
        cow.events = listOf(Pregnancy(animalId = 7, openedAt = 1L))
        assertTrue(CowFilter.PREGNANT.matches(cow))
        assertFalse(CowFilter.EMPTY_COW.matches(cow))
    }

    @Test
    fun aDeadCowIsNotEmpty() {
        val cow = animal("פרה")
        cow.isCorpse = true
        assertFalse(CowFilter.EMPTY_COW.matches(cow))
    }

    @Test
    fun allShowsEverythingAndTheGroupsSegmentHasNoFilter() {
        assertTrue(CowFilter.ALL.matches(animal("שור")))
        assertTrue(CowFilter.optionsOf(FilterGroup.GROUPS).isEmpty())
    }
}
