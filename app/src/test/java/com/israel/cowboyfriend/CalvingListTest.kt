package com.israel.cowboyfriend

import com.israel.cowboyfriend.DB.CalvingRowDto
import com.israel.cowboyfriend.classes.Calving
import com.israel.cowboyfriend.classes.CalvingDifficulty
import com.israel.cowboyfriend.classes.CalvingOutcome
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.classes.Treatment
import com.israel.cowboyfriend.classes.TreatmentType
import com.israel.cowboyfriend.global.toCalving
import com.israel.cowboyfriend.offline.CowJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The list of calvings of a mother: a row of the table as a Calving, and the list on the phone */
class CalvingListTest {

    @Test
    fun aRowOfTheTableBecomesACalving() {
        val row = CalvingRowDto(
            mother_id = 12, calved_at = "2026-09-03T18:41:02.882076+00:00", difficulty = 2,
            id = "u-1", calf_id = 44, calf_outcome = "alive", recorded_by = "a@b.c", created_at = "2026-09-03T19:00:00+00:00"
        )
        val calving = row.toCalving()
        assertEquals("u-1", calving.id)
        assertEquals(12, calving.motherId)
        assertEquals(2, calving.difficulty)
        assertTrue(calving.isHard())
        assertEquals(CalvingOutcome.ALIVE, calving.outcome)
        assertEquals(listOf(44), calving.calfIds)
        assertEquals("a@b.c", calving.recordedBy)
        assertTrue(calving.calvedAt > 0L)
        assertTrue(calving.recordedAt!! >= calving.calvedAt)
    }

    @Test
    fun aRowOfADeadCalfHasNoCalf() {
        val calving = CalvingRowDto(mother_id = 12, calved_at = "2026-09-03T18:41:02+00:00", calf_outcome = "dead").toCalving()
        assertEquals(CalvingOutcome.DEAD, calving.outcome)
        assertTrue(calving.calfIds.isEmpty())
    }

    @Test
    fun aRowReadWithOnlyTheOldColumnsStillWorks() {
        val calving = CalvingRowDto(mother_id = 5, calved_at = "2026-01-01T00:00:00+00:00", difficulty = 0).toCalving()
        assertNull(calving.id)
        assertEquals(CalvingOutcome.ALIVE, calving.outcome)
        assertFalse(calving.isHard())
    }

    @Test
    fun theListSurvivesTheJsonOfThePhone() {
        val mom = Cow.create(12, null, "נקבה", null, "a@b.c", null, 1.0, 2.0, null, 10L, "פרה", null, true) as Mom
        mom.id = 12
        mom.calvings = listOf(
            Calving(
                id = "u-1", motherId = 12, calvedAt = 1_000L, sireId = 3, litterSize = 2, difficulty = CalvingDifficulty.CAESAREAN,
                outcome = CalvingOutcome.ALIVE, calfIds = listOf(44, 45), latitude = 32.9, longitude = 35.7, notes = "n",
                recordedBy = "a@b.c", recordedAt = 2_000L
            ),
            Calving(motherId = 12, calvedAt = 5_000L, outcome = CalvingOutcome.DEAD)
        )
        val back = CowJson.fromJson(JSONObject(CowJson.toJson(mom).toString())) as Mom
        assertEquals(mom.calvings, back.calvings)
        assertEquals(listOf(44, 45), back.calfIds())
    }

    @Test
    fun aCowSavedBeforeTheListExistedHasAnEmptyList() {
        val mom = Cow.create(12, null, "נקבה", null, null, null, null, null, null, null, "פרה", null, null) as Mom
        val json = CowJson.toJson(mom)
        json.remove("calvings")
        assertTrue((CowJson.fromJson(json) as Mom).calvings.isEmpty())
    }
}

/** The class Treatment (a vaccine, a medicine or an action) */
class TreatmentTest {

    private val day = 86_400_000L
    private val now = 1_000 * day

    @Test
    fun aTreatmentHasSensibleDefaults() {
        val treatment = Treatment()
        assertEquals(TreatmentType.MEDICINE, treatment.type)
        assertTrue(treatment.animalIds.isEmpty())
        assertFalse(treatment.isForGroup())
        assertFalse(treatment.isOpen(now))
        assertFalse(treatment.isInWithdrawal(now))
        assertFalse(treatment.isNextDoseDue(now))
    }

    @Test
    fun aTreatmentOfAGroupAppliesToItsAnimals() {
        val vaccine = Treatment(type = TreatmentType.VACCINE, groupId = "g-1", animalIds = listOf(3, 4, 5))
        assertTrue(vaccine.isForGroup())
        assertTrue(vaccine.appliesTo(4))
        assertFalse(vaccine.appliesTo(9))
    }

    @Test
    fun anOpenTreatmentIsOpenUntilItsDay() {
        val treatment = Treatment(treatedUntil = now + 2 * day)
        assertTrue(treatment.isOpen(now))
        assertTrue(treatment.isOpen(now + 2 * day))
        assertFalse(treatment.isOpen(now + 3 * day))
    }

    @Test
    fun theWaitingTimeOfTheMilkOrTheMeatIsCounted() {
        assertTrue(Treatment(meatWithdrawalUntil = now + day).isInWithdrawal(now))
        assertTrue(Treatment(milkWithdrawalUntil = now + day).isInWithdrawal(now))
        assertFalse(Treatment(meatWithdrawalUntil = now - day).isInWithdrawal(now))
    }

    @Test
    fun theNextDoseIsDueFromTheDayOfTheReminder() {
        val treatment = Treatment(nextDoseDate = now + 10 * day, reminderDaysBefore = 3)
        assertFalse(treatment.isNextDoseDue(now + 6 * day))
        assertTrue(treatment.isNextDoseDue(now + 7 * day))
        assertTrue(treatment.isNextDoseDue(now + 11 * day))
        //without a reminder it is due on its day
        assertFalse(Treatment(nextDoseDate = now + day).isNextDoseDue(now))
        assertTrue(Treatment(nextDoseDate = now + day).isNextDoseDue(now + day))
    }

    @Test
    fun theTypeIsReadFromTheSavedText() {
        assertEquals(TreatmentType.VACCINE, TreatmentType.fromStored("vaccine"))
        assertEquals(TreatmentType.ACTION, TreatmentType.fromStored(" Action "))
        //the text that the server holds for pest control
        assertEquals(TreatmentType.PEST_CONTROL, TreatmentType.fromStored("pest_control"))
        assertEquals(TreatmentType.MEDICINE, TreatmentType.fromStored(null))
        assertEquals(TreatmentType.MEDICINE, TreatmentType.fromStored("???"))
    }
}

/** The fields of an existing or a bought animal: origin, purchase, electronic tag, group, and the calvings before arrival */
class PurchasedAnimalTest {

    private fun cow(type: String): Cow =
        Cow.create(9, null, "נקבה", null, "a@b.c", null, null, null, null, null, type, null, null)

    @Test
    fun anAnimalHasNoOriginAndNoPurchaseByDefault() {
        val cow = cow("פרה")
        assertNull(cow.origin)
        assertNull(cow.purchase)
        assertFalse(cow.birthDateEstimated)
        assertNull(cow.electronicTag)
        assertNull(cow.groupId)
        assertFalse(cow.isPurchased())
    }

    @Test
    fun anAnimalIsPurchasedWhenTheOriginOrThePurchaseSaysSo() {
        val byOrigin = cow("פרה").also { it.origin = com.israel.cowboyfriend.classes.Origin.PURCHASED }
        val byPurchase = cow("שור").also { it.purchase = com.israel.cowboyfriend.classes.PurchaseInfo(seller = "Dan") }
        val born = cow("עגל").also { it.origin = com.israel.cowboyfriend.classes.Origin.BORN_IN_HERD }
        assertTrue(byOrigin.isPurchased())
        assertTrue(byPurchase.isPurchased())
        assertFalse(born.isPurchased())
    }

    @Test
    fun theOriginIsReadFromTheSavedText() {
        assertEquals(com.israel.cowboyfriend.classes.Origin.PURCHASED, com.israel.cowboyfriend.classes.Origin.fromStored("purchased"))
        assertEquals(com.israel.cowboyfriend.classes.Origin.BORN_IN_HERD, com.israel.cowboyfriend.classes.Origin.fromStored(" Born_In_Herd "))
        //not known stays not known, it is not turned into "born in the herd"
        assertNull(com.israel.cowboyfriend.classes.Origin.fromStored(null))
        assertNull(com.israel.cowboyfriend.classes.Origin.fromStored("???"))
    }

    @Test
    fun theFieldsSurviveTheJsonOfThePhoneAndAConversion() {
        val mom = cow("פרה") as Mom
        mom.id = 9
        mom.origin = com.israel.cowboyfriend.classes.Origin.PURCHASED
        mom.birthDateEstimated = true
        mom.purchase = com.israel.cowboyfriend.classes.PurchaseInfo(seller = "Dan", purchaseDate = 5_000L, price = 4200.5)
        mom.electronicTag = "982000123456789"
        mom.groupId = "g-1"
        mom.calvingsBeforeArrival = 3
        mom.calvings = listOf(Calving(motherId = 9, calvedAt = 7_000L))

        val back = CowJson.fromJson(JSONObject(CowJson.toJson(mom).toString())) as Mom
        assertEquals(com.israel.cowboyfriend.classes.Origin.PURCHASED, back.origin)
        assertTrue(back.birthDateEstimated)
        assertEquals(mom.purchase, back.purchase)
        assertEquals("982000123456789", back.electronicTag)
        assertEquals("g-1", back.groupId)
        assertEquals(3, back.calvingsBeforeArrival)

        //a heifer that became a cow keeps them
        val converted = mom.convertTo("מבכירה") as Mom
        assertEquals(mom.purchase, converted.purchase)
        assertEquals("g-1", converted.groupId)
        assertEquals(3, converted.calvingsBeforeArrival)
    }

    @Test
    fun aCowSavedBeforeTheFieldsExistedHasNone() {
        val json = CowJson.toJson(cow("פרה"))
        listOf("origin", "birth_date_estimated", "purchase", "electronic_tag", "group_id", "calvings_before_arrival").forEach { json.remove(it) }
        val back = CowJson.fromJson(json)
        assertNull(back.origin)
        assertNull(back.purchase)
        assertNull((back as Mom).calvingsBeforeArrival)
    }

    @Test
    fun theKnownCalvingsAreTheOnesBeforeArrivalAndTheOnesOfTheList() {
        val mom = cow("פרה") as Mom
        assertEquals(0, mom.totalCalvings())
        mom.calvingsBeforeArrival = 3
        mom.calvings = listOf(Calving(motherId = 9), Calving(motherId = 9))
        assertEquals(5, mom.totalCalvings())
    }

    //an abortion is in the list of the female (so it is shown) but it is not a calving
    @Test
    fun anAbortionIsInTheListButIsNotACalving() {
        val mom = cow("פרה") as Mom
        mom.calvings = listOf(
            Calving(motherId = 9, calvedAt = 100L, difficulty = CalvingDifficulty.NONE),
            Calving(motherId = 9, calvedAt = 200L, difficulty = CalvingDifficulty.HARD_PULL, outcome = CalvingOutcome.ABORTED)
        )
        assertEquals(2, mom.calvings.size)
        assertEquals(1, mom.totalCalvings())
        assertEquals(1, mom.abortionsCount())
        //the last calving and the hard ones are not the abortion
        assertEquals(100L, mom.lastCalving()!!.calvedAt)
        assertEquals(0, mom.hardCalvingsInList())
    }

    @Test
    fun anAbortionAloneDoesNotMakeAHeiferACow() {
        val mom = cow("פרה") as Mom
        mom.calvings = listOf(Calving(motherId = 9, outcome = CalvingOutcome.ABORTED))
        assertEquals(0, mom.totalCalvings())
        assertEquals(1, mom.abortionsCount())
        assertFalse(mom.hasCalved())
        assertTrue(mom.isHeifer())
        assertNull(mom.lastCalving())
    }
}
