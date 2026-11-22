package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Bull
import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.displayKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The classes of the animals (stage 2: Cow and its three classes) and the class Calving */
class CowClassesTest {

    private fun make(type: String?, gender: String? = null): Cow =
        Cow.create(7, null, gender, null, "a@b.c", null, null, null, null, null, type, null, null)

    @Test
    fun theClassIsChosenFromTheSavedType() {
        assertTrue(make("עגל") is Calf)
        assertTrue(make("מבכירה") is Mom)
        assertTrue(make("פרה") is Mom)
        assertTrue(make("שור") is Bull)
        //a type saved in English is understood too
        assertTrue(make("calf") is Calf)
    }

    @Test
    fun anUnknownTypeIsABullWhenMaleAndAMomOtherwise() {
        assertTrue(make(null, "זכר") is Bull)
        assertTrue(make("", "נקבה") is Mom)
        assertTrue(make("???", null) is Mom)
    }

    @Test
    fun theSavedTypeTextIsKeptAsItIs() {
        assertEquals("???", make("???").cowType)
        assertEquals("פרה", make("פרה").cowType)
    }

    @Test
    fun convertKeepsTheCommonFieldsAndDropsTheFieldsOfTheOldClass() {
        val calf = make("עגל") as Calf
        calf.id = 41
        calf.comment = "c"
        calf.created_at = 1000L
        calf.mirroredHealthIssues = listOf("lameness")
        calf.momId = 5
        calf.momLabel = "5 ’24"
        calf.pendingSync = true
        calf.with_mom = 777L
        calf.calvingDifficulty = CalvingDifficulty.HARD_PULL

        val cow = calf.convertTo("פרה")
        assertTrue(cow is Mom)
        assertNotSame(calf, cow)
        assertEquals("פרה", cow.cowType)
        assertEquals(41, cow.id)
        assertEquals("c", cow.comment)
        assertEquals(1000L, cow.created_at)
        assertEquals(listOf("lameness"), cow.healthIssues)
        //the mother of an animal that was born in the herd stays for its whole life
        assertEquals(5, cow.momId)
        assertEquals("5 ’24", cow.momLabel)
        assertTrue(cow.pendingSync)
        //a mother has no with mom and no difficulty of birth: they stay only in the old object
        assertNull((cow as Mom).num_of_calvings)
        assertEquals(777L, calf.with_mom)
        assertTrue(calf is Calf)
        assertEquals("עגל", calf.cowType)
    }

    @Test
    fun theFieldsOfAMomAreKeptWhenTheClassStaysMom() {
        val heifer = make("מבכירה") as Mom
        heifer.num_of_calvings = 2
        heifer.lastCalvingAt = 5L
        heifer.lastCalvingDifficulty = 3
        heifer.hardCalvings = 1
        val cow = heifer.convertTo("פרה") as Mom
        assertEquals(2, cow.num_of_calvings)
        assertEquals(5L, cow.lastCalvingAt)
        assertEquals(3, cow.lastCalvingDifficulty)
        assertEquals(1, cow.hardCalvings)
    }

    @Test
    fun withMomExistsOnlyInACalf() {
        val withMom = Cow.create(1, null, null, null, null, null, null, null, null, 10L, "עגל", 10L, null)
        assertEquals(10L, (withMom as Calf).with_mom)
        //a cow row that holds a with mom value (an old row) does not keep it
        val cow = Cow.create(1, null, null, null, null, null, null, null, null, 10L, "פרה", 10L, null)
        assertTrue(cow is Mom)
    }

    @Test
    fun aCalfKeepsItsFieldsInTheJsonOfThePhone() {
        val calf = Cow.create(3, null, "זכר", null, "a@b.c", null, 1.0, 2.0, null, 10L, "עגל", 10L, true) as Calf
        calf.calvingDifficulty = CalvingDifficulty.CAESAREAN
        val back = com.israel.cowboyfriend.offline.CowJson.fromJson(org.json.JSONObject(com.israel.cowboyfriend.offline.CowJson.toJson(calf).toString()))
        assertTrue(back is Calf)
        assertEquals(10L, (back as Calf).with_mom)
        assertEquals(CalvingDifficulty.CAESAREAN, back.calvingDifficulty)
        assertEquals(calf, back)
    }

    @Test
    fun convertToTheSameTypeGivesTheSameObject() {
        val cow = make("פרה")
        assertSame(cow, cow.convertTo("פרה"))
    }

    @Test
    fun aFirstCowBecomingACowIsStillAMomWithTheNewText() {
        val heifer = make("מבכירה")
        val cow = heifer.convertTo("פרה")
        assertTrue(cow is Mom)
        assertEquals("פרה", cow.cowType)
    }

    @Test
    fun equalsCountsTheSameFieldsAsTheOldDataClass() {
        val a = make("פרה")
        val b = make("פרה")
        assertEquals(a, b)
        assertEquals(a.hashCode(), b.hashCode())
        //a field that is not in the constructor is not counted (like before)
        b.id = 9
        assertEquals(a, b)
        b.comment = "x"
        assertFalse(a == b)
    }

    @Test
    fun aCalvingHasSensibleDefaults() {
        val calving = Calving(motherId = 12)
        assertEquals(1, calving.litterSize)
        assertEquals(CalvingDifficulty.NONE, calving.difficulty)
        assertEquals(CalvingOutcome.ALIVE, calving.outcome)
        assertTrue(calving.calfIds.isEmpty())
        assertFalse(calving.isHard())
        assertFalse(calving.isMultiple())
    }

    @Test
    fun aHardCalvingAndTwinsAreRecognized() {
        val calving = Calving(motherId = 12, difficulty = CalvingDifficulty.CAESAREAN, litterSize = 2)
        assertTrue(calving.isHard())
        assertTrue(calving.isMultiple())
        assertFalse(Calving(difficulty = CalvingDifficulty.EASY_PULL).isHard())
    }

    @Test
    fun theOutcomeIsReadFromTheSavedText() {
        assertEquals(CalvingOutcome.ALIVE, CalvingOutcome.fromStored("alive"))
        assertEquals(CalvingOutcome.DEAD, CalvingOutcome.fromStored("dead"))
        assertEquals(CalvingOutcome.ABORTED, CalvingOutcome.fromStored(" Aborted "))
        //an empty or unknown text is like the default of the column calf_outcome
        assertEquals(CalvingOutcome.ALIVE, CalvingOutcome.fromStored(null))
        assertEquals(CalvingOutcome.ALIVE, CalvingOutcome.fromStored("???"))
    }
}

/** The list of calvings of a mother (Mom.calvings): the calves of a mother are found through it */
class MomCalvingsTest {

    private fun mom(): Mom =
        Cow.create(7, null, "נקבה", null, "a@b.c", null, null, null, null, null, "פרה", null, null) as Mom

    private val day = 86_400_000L

    @Test
    fun aMomStartsWithNoCalvings() {
        val mom = mom()
        assertTrue(mom.calvings.isEmpty())
        assertNull(mom.lastCalving())
        assertEquals(0, mom.hardCalvingsInList())
        assertTrue(mom.calfIds().isEmpty())
    }

    @Test
    fun theLastCalvingAndTheHardOnesAreWorkedOutFromTheList() {
        val mom = mom()
        mom.calvings = listOf(
            Calving(motherId = 7, calvedAt = 10 * day, difficulty = CalvingDifficulty.HARD_PULL, calfIds = listOf(11)),
            Calving(motherId = 7, calvedAt = 400 * day, difficulty = CalvingDifficulty.NONE, calfIds = listOf(12)),
            Calving(motherId = 7, calvedAt = 200 * day, difficulty = CalvingDifficulty.CAESAREAN)
        )
        assertEquals(400 * day, mom.lastCalving()!!.calvedAt)
        assertEquals(2, mom.hardCalvingsInList())
    }

    @Test
    fun theCalvesOfAMotherComeFromAllHerCalvingsOldestFirstWithoutRepeats() {
        val mom = mom()
        mom.calvings = listOf(
            Calving(motherId = 7, calvedAt = 300 * day, litterSize = 2, calfIds = listOf(21, 22)),
            Calving(motherId = 7, calvedAt = 100 * day, calfIds = listOf(20)),
            Calving(motherId = 7, calvedAt = 500 * day, calfIds = listOf(22))
        )
        assertEquals(listOf(20, 21, 22), mom.calfIds())
    }

    @Test
    fun theListSurvivesAConversionThatKeepsTheClassMom() {
        val heifer = Cow.create(7, null, "נקבה", null, null, null, null, null, null, null, "מבכירה", null, null) as Mom
        heifer.calvings = listOf(Calving(motherId = 7, calvedAt = 5L))
        val cow = heifer.convertTo("פרה") as Mom
        assertEquals(1, cow.calvings.size)
    }

    @Test
    fun theListIsKeptWhenAChangeFromTheServerReplacesTheCow() {
        val old = mom().also { it.id = 1; it.calvings = listOf(Calving(motherId = 1, calvedAt = 5L)) }
        val incoming = mom().also { it.id = 1; it.comment = "new" }
        val result = com.israel.cowboyfriend.global.CowListMerge.upsert(listOf(old), incoming)!!
        assertEquals(1, (result[0] as Mom).calvings.size)
    }

    @Test
    fun aChangeInTheListMakesTheCardDrawnAgain() {
        val a = mom()
        val before = a.displayKey()
        a.calvings = listOf(Calving(motherId = 7, calvedAt = 5L))
        assertFalse(before == a.displayKey())
    }
}
