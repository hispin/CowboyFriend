package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowStages
import com.israel.cowboyfriend.classes.WeanedFor
import com.israel.cowboyfriend.global.CowLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

//where a weaned young one goes: by its sex, unless it was weaned for sale or for fattening
class WeanedForTest {

    private fun weaned(sex: String, purpose: String?): Cow {
        val cow = Cow.create(12, null, sex, null, "a@b.c", null, null, null, null, null, "עגל", null, null)
        cow.id = 7
        cow.weanedAt = 1000L
        cow.weanedFor = purpose
        return cow
    }

    private fun stageOf(cow: Cow): Int? = CowStages.derive(cow, nursing = false, eventsKnown = true)

    @Test
    fun toRaiseOrToBreedItMovesOnByItsSex() {
        assertEquals(CowLabels.TYPE_HEIFER, stageOf(weaned("נקבה", null)))
        assertEquals(CowLabels.TYPE_BREEDING_CALF, stageOf(weaned("זכר", null)))
    }

    @Test
    fun forSaleOrForFatteningItStaysYoung() {
        assertNull(stageOf(weaned("נקבה", WeanedFor.SALE)))
        assertNull(stageOf(weaned("זכר", WeanedFor.FATTENING)))
        assertEquals(R.string.wean_sale, WeanedFor.labelRes(weaned("נקבה", WeanedFor.SALE)))
    }

    @Test
    fun thePurposeIsShownOnlyWhileItIsWeanedAndYoung() {
        val cow = weaned("נקבה", WeanedFor.SALE)
        assertNull(WeanedFor.labelRes(cow.convertTo("עגלת גידול")))
        (cow as Calf).weanedAt = null
        assertNull(WeanedFor.labelRes(cow))
    }
}
