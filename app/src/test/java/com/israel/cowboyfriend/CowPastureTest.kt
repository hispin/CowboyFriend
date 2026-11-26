package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowExtras
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.serverKey
import com.israel.cowboyfriend.offline.CowJson
import com.israel.cowboyfriend.offline.CowPasture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** the grazing area of an animal: it stays with the animal, it is kept on the phone, and it is sent by a change of its own */
class CowPastureTest {

    private fun heifer(): Cow =
        Cow.create(90, null, "נקבה", null, "a@b.c", null, null, null, null, null, CowLabels.storedType(CowLabels.TYPE_HEIFER), null, null).also { it.id = 9 }

    @Test
    fun theAreaStaysWhenTheTypeChangesAndOnThePhone() {
        val animal = heifer()
        assertNull(CowJson.fromJson(CowJson.toJson(animal)).pastureId)
        animal.pastureId = "area-1"
        assertEquals("area-1", animal.convertTo(CowLabels.storedType(CowLabels.TYPE_COW)).pastureId)
        assertEquals("area-1", CowJson.fromJson(CowJson.toJson(animal)).pastureId)
    }

    //another area is a change that the list shows; the columns of a new animal do not hold it (it is sent by itself, see CowPasture)
    @Test
    fun anotherAreaIsAChangeAndItIsNotOneOfTheColumnsOfANewAnimal() {
        val animal = heifer()
        val before = animal.serverKey()
        animal.pastureId = "area-1"
        assertNotEquals(before, animal.serverKey())
        assertFalse(CowPasture.COLUMN in CowExtras.columnsOf(animal))
    }

    @Test
    fun theRefusalOfADatabaseWithoutTheColumnIsKnown() {
        assertTrue(CowPasture.isMissingColumn(Exception("Could not find the 'pasture_id' column of 'CowDetails' in the schema cache")))
        assertFalse(CowPasture.isMissingColumn(Exception("new row violates row-level security policy")))
    }
}
