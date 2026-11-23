package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Calf
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.offline.CowJson
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

//"seen today" that can be taken back: the day before is kept when an animal is marked, and kept on the phone
class SeenUndoTest {

    private val day = 86_400_000L
    private val now = 1_795_347_000_000L

    private fun cow(type: String, lastSeen: Long?): Cow {
        val cow = Cow.create(94, 24, null, null, "a@b.c", null, 32.9, 35.7, null, lastSeen, type, null, true)
        cow.id = 94
        return cow
    }

    @Test
    fun markKeepsTheDayBeforeAndUndoGoesBack() {
        val calf = cow("עגל", now - 7 * day)
        calf.markSeenNow(now)
        assertEquals(now, calf.last_seen_at)
        assertTrue(calf.canUndoSeenToday(now))
        assertTrue(calf.undoSeenToday(now))
        assertEquals(now - 7 * day, calf.last_seen_at)
        assertFalse(calf.canUndoSeenToday(now))
    }

    @Test
    fun anAnimalThatWasNeverSeenGoesBackToNeverSeen() {
        val calf = cow("עגל", null)
        calf.markSeenNow(now)
        assertTrue(calf.undoSeenToday(now))
        assertNull(calf.last_seen_at)
    }

    //a mark whose day before was lost (calf 90 on the phone) used to be locked: now it can be cleared and goes back to "not known"
    @Test
    fun aMarkWhoseDayBeforeWasLostCanStillBeCleared() {
        val calf = cow("עגל", now)
        assertFalse(calf.prevSeenKnown)
        assertTrue(calf.canUndoSeenToday(now))
        assertTrue(calf.undoSeenToday(now))
        assertNull(calf.last_seen_at)
        //an animal that was not seen today has nothing to take back
        assertFalse(calf.undoSeenToday(now))
    }

    @Test
    fun theDayBeforeIsKeptOnThePhone() {
        val calf = cow("עגל", now - 3 * day)
        calf.markSeenNow(now)
        val back = CowJson.fromJson(JSONObject(CowJson.toJson(calf).toString()))
        assertTrue(back.prevSeenKnown)
        assertEquals(now - 3 * day, back.prevSeenAt)
        assertTrue(back.undoSeenToday(now))
        assertEquals(now - 3 * day, back.last_seen_at)
    }

    @Test
    fun undoTakesAwayTheWithMomOfToday() {
        val calf = cow("עגל", now - day) as Calf
        calf.markSeenNow(now)
        calf.with_mom = calf.last_seen_at
        calf.undoSeenToday(now)
        assertNull(calf.with_mom)
    }

    @Test
    fun markingAgainTodayKeepsTheFirstDayBefore() {
        val calf = cow("עגל", now - 2 * day)
        calf.markSeenNow(now)
        calf.markSeenNow(now + 60_000)
        calf.undoSeenToday(now + 60_000)
        assertEquals(now - 2 * day, calf.last_seen_at)
    }
}
