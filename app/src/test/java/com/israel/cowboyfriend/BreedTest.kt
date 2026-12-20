package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowExtras
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.offline.CowJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The breed of an animal goes with it: to the copy on the phone, to the server and back, and to another stage */
class BreedTest {

    private fun animal(breed: String?): Cow = Mom(
        number = 5, number_mom = null, gender = null, image_url = null, user_id = null, comment = null, latitude = null, longitude = null,
        location_updated_at = null, last_seen_at = null, cowType = CowLabels.storedType(CowLabels.TYPE_COW), isMarkedTag = null
    ).also { it.breed = breed }

    @Test
    fun theBreedIsKeptOnThePhone() {
        assertEquals("דורפר", CowJson.fromJson(JSONObject(CowJson.toJson(animal("דורפר")).toString())).breed)
        assertNull(CowJson.fromJson(JSONObject(CowJson.toJson(animal(null)).toString())).breed)
    }

    @Test
    fun theBreedStaysWhenTheStageChanges() {
        assertEquals("דורפר", animal("דורפר").convertTo(CowLabels.storedType(CowLabels.TYPE_BULL)).breed)
    }

    @Test
    fun anUnknownBreedIsNotSentWithANewAnimal() {
        assertEquals("דורפר", CowExtras.columnsOf(animal("דורפר"))["breed"])
        assertFalse(CowExtras.columnsOf(animal(null)).containsKey("breed"))
    }

    @Test
    fun anEditSendsTheBreedOnlyWhenItWasChanged() {
        fun sent(before: String?, after: String?) = JSONObject().also { CowJson.putChanged(it, animal(after), animal(before)) }
        assertFalse(sent(null, null).has("breed"))
        assertFalse(sent("דורפר", "דורפר").has("breed"))
        assertEquals("סאפוק", sent("דורפר", "סאפוק").getString("breed"))
        //back to "unknown": the server forgets it
        assertEquals(true, sent("דורפר", null).isNull("breed") && sent("דורפר", null).has("breed"))
    }

    @Test
    fun aServerWithoutTheColumnGivesNoBreed() {
        val cow = animal(null)
        CowExtras.fromJson(JSONObject("{}")).applyTo(cow)
        assertNull(cow.breed)
        CowExtras.fromJson(JSONObject("{\"breed\":\"סאפוק\"}")).applyTo(cow)
        assertEquals("סאפוק", cow.breed)
    }
}
