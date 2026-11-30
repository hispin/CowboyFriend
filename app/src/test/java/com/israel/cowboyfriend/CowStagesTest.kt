package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Pregnancy
import com.israel.cowboyfriend.global.CowLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

//the stages of an animal and how it moves from one to the next (the document "טבלת המעברים")
class CowStagesTest {

    private val now = Calendar.getInstance().apply { set(2026, Calendar.NOVEMBER, 23, 12, 0, 0) }.timeInMillis

    private fun yearsAgo(years: Int, extraDays: Int = 0): Long =
        Calendar.getInstance().apply { timeInMillis = now; add(Calendar.YEAR, -years); add(Calendar.DAY_OF_YEAR, -extraDays) }.timeInMillis

    //the age of an adult female, and an age below it, of the species of the app (3 and 2 in the cattle app, 2 and 1 in the sheep app)
    private val adult = CowStages.COW_AGE_YEARS
    private val young = adult - 1

    private fun animal(type: String, gender: String?, born: Long? = null): Cow {
        val cow = Cow.create(12, null, gender, null, "a@b.c", null, null, null, null, null, type, null, null)
        cow.id = 7
        cow.created_at = born
        return cow
    }

    private fun pregnant(cow: Cow) {
        (cow as Mom).events = listOf(Pregnancy(animalId = 7, openedAt = now - 100 * 86_400_000L))
    }

    @Test
    fun aNewTypeMakesTheRightClass() {
        assertTrue(animal("עגל", "נקבה") is Calf)
        assertTrue(animal("עגלת גידול", "נקבה") is Mom)
        assertTrue(animal("מבכירה", "נקבה") is Mom)
        assertTrue(animal("פרה", "נקבה") is Mom)
        assertEquals(CowLabels.TYPE_BREEDING_CALF, CowLabels.typeIndex("עגל רביה"))
        assertEquals(CowLabels.TYPE_BULL, CowLabels.typeIndex("פר"))
        assertEquals(CowLabels.TYPE_STEER, CowLabels.typeIndex("שור"))
        //a male that is not a calf is not a mother
        assertFalse(animal("עגל רביה", "זכר") is Mom)
        assertFalse(animal("פר", "זכר") is Mom)
        assertFalse(animal("שור", "זכר") is Mom)
    }

    @Test
    fun aWeanedFemaleCalfBecomesAHeifer() {
        val calf = animal("עגל", "נקבה") as Calf
        assertNull(CowStages.derive(calf, nursing = false, eventsKnown = true, now = now))
        calf.weanedAt = now
        assertEquals(CowLabels.TYPE_HEIFER, CowStages.derive(calf, nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun aWeanedMaleCalfBecomesABreedingCalf() {
        val calf = animal("עגל", "זכר") as Calf
        calf.weanedAt = now
        assertEquals(CowLabels.TYPE_BREEDING_CALF, CowStages.derive(calf, nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun aWeanedCalfWithoutAGenderStaysACalf() {
        val calf = animal("עגל", null) as Calf
        calf.weanedAt = now
        assertNull(CowStages.derive(calf, nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun aHeifer_pregnantOrNursing_becomesAFirstCow() {
        val pregnantOne = animal("עגלת גידול", "נקבה", yearsAgo(young))
        pregnant(pregnantOne)
        assertEquals(CowLabels.TYPE_FIRST_COW, CowStages.derive(pregnantOne, nursing = false, eventsKnown = true, now = now))
        val nursingOne = animal("עגלת גידול", "נקבה", yearsAgo(young))
        assertEquals(CowLabels.TYPE_FIRST_COW, CowStages.derive(nursingOne, nursing = true, eventsKnown = false, now = now))
        //neither: she stays a heifer
        assertNull(CowStages.derive(animal("עגלת גידול", "נקבה", yearsAgo(young)), nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun aFirstCowThatIsNeitherPregnantNorNursingGoesBackToAHeifer() {
        val cow = animal("מבכירה", "נקבה", yearsAgo(young))
        assertEquals(CowLabels.TYPE_HEIFER, CowStages.derive(cow, nursing = false, eventsKnown = true, now = now))
        //pregnant, or nursing: she stays
        pregnant(cow)
        assertNull(CowStages.derive(cow, nursing = false, eventsKnown = true, now = now))
        assertNull(CowStages.derive(animal("מבכירה", "נקבה", yearsAgo(young)), nursing = true, eventsKnown = true, now = now))
    }

    @Test
    fun aFirstCowIsNotSentBackWhenTheEventsAreNotKnown() {
        //the events were not read (no network): "no pregnancy" may only be "not known yet"
        assertNull(CowStages.derive(animal("מבכירה", "נקבה", yearsAgo(young)), nursing = false, eventsKnown = false, now = now))
    }

    @Test
    fun aFirstCowWithoutABirthDateStays() {
        assertNull(CowStages.derive(animal("מבכירה", "נקבה", null), nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun atTheAdultAgeAHeiferOrAFirstCowIsACow() {
        //the adult age minus a day: not yet; the adult age: yes
        assertNull(CowStages.derive(animal("עגלת גידול", "נקבה", yearsAgo(adult, -1)), nursing = false, eventsKnown = true, now = now))
        assertEquals(CowLabels.TYPE_COW, CowStages.derive(animal("עגלת גידול", "נקבה", yearsAgo(adult)), nursing = false, eventsKnown = true, now = now))
        //in any state: also nursing
        assertEquals(CowLabels.TYPE_COW, CowStages.derive(animal("מבכירה", "נקבה", yearsAgo(adult + 1)), nursing = true, eventsKnown = true, now = now))
    }

    @Test
    fun aCowStaysACowWhateverItsAge() {
        assertNull(CowStages.derive(animal("פרה", "נקבה", yearsAgo(0)), nursing = false, eventsKnown = true, now = now))
        assertNull(CowStages.derive(animal("פרה", "נקבה", null), nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun theMaleStagesChangeOnlyByTheUser() {
        assertNull(CowStages.derive(animal("עגל רביה", "זכר", yearsAgo(5)), nursing = false, eventsKnown = true, now = now))
        assertNull(CowStages.derive(animal("פר", "זכר", yearsAgo(5)), nursing = false, eventsKnown = true, now = now))
        assertNull(CowStages.derive(animal("שור", "זכר", yearsAgo(5)), nursing = false, eventsKnown = true, now = now))
    }

    @Test
    fun aDeadAnimalDoesNotChange() {
        val calf = animal("עגל", "נקבה") as Calf
        calf.weanedAt = now
        calf.isCorpse = true
        assertNull(CowStages.derive(calf, nursing = false, eventsKnown = true, now = now))
    }
}
