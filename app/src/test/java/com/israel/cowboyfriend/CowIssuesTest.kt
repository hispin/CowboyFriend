package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Mom
import com.israel.cowboyfriend.global.CowIssues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

//the rules of "needs attention" must agree with the view cow_status of the database (supabase/tours_schema.sql)
class CowIssuesTest {

    private val now = 1_000_000_000_000L
    private val day = 86_400_000L

    private fun cow(type: String, lastSeen: Long?, withMom: Long? = null, tag: Boolean? = true, lat: Double? = 1.0) =
        Cow.create(1, null, null, null, null, null, lat, lat, null, lastSeen, type, withMom, tag)

    @Test
    fun healthyCowSeenRecentlyHasNoIssue() {
        assertTrue(CowIssues.of(cow("פרה", now - day), now).isEmpty())
    }

    @Test
    fun calfWithoutMomOrTagIsReported() {
        val issues = CowIssues.of(cow("עגל", now - day, withMom = null, tag = false), now)
        assertEquals(listOf("calf_without_mom", "calf_without_tag"), issues)
    }

    @Test
    fun calfSeenWithItsMotherIsFine() {
        assertTrue(CowIssues.of(cow("עגל", now - day, withMom = now - day), now).isEmpty())
    }

    @Test
    fun notSeenForFourteenDaysAndNeverSeen() {
        assertEquals(listOf("not_seen_14d"), CowIssues.of(cow("פרה", now - 14 * day), now))
        assertEquals(listOf("never_seen"), CowIssues.of(cow("פרה", null), now))
    }

    @Test
    fun missingLocationAndHealthProblem() {
        val c = cow("שור", now, lat = null)
        c.mirroredHealthIssues = listOf("lameness")
        assertEquals(listOf("health_issue", "no_location"), CowIssues.of(c, now))
    }

    @Test
    fun corpseNeverNeedsAttention() {
        val c = cow("עגל", null, tag = false)
        c.isCorpse = true
        assertTrue(CowIssues.of(c, now).isEmpty())
    }

    //a hard calving (a hard pull or worse) in the last 21 days: the cow is watched for the problems that follow it
    @Test
    fun hardCalvingInTheLastThreeWeeksIsReported() {
        val c = cow("פרה", now - day) as Mom
        c.lastCalvingAt = now - 20 * day
        c.lastCalvingDifficulty = 2
        assertEquals(listOf("hard_calving"), CowIssues.of(c, now))
    }

    @Test
    fun hardCalvingOlderThanThreeWeeksOrEasyCalvingIsNotReported() {
        val old = cow("פרה", now - day) as Mom
        old.lastCalvingAt = now - 21 * day
        old.lastCalvingDifficulty = 3
        assertTrue(CowIssues.of(old, now).isEmpty())

        val easy = cow("פרה", now - day) as Mom
        easy.lastCalvingAt = now - day
        easy.lastCalvingDifficulty = 1
        assertTrue(CowIssues.of(easy, now).isEmpty())
    }

    //"pregnant" is a state of the cow, not a problem: it does not make the cow need attention
    @Test
    fun aPregnantCowDoesNotNeedAttention() {
        val c = cow("פרה", now - day) as Mom
        c.mirroredHealthIssues = listOf("pregnant")
        assertTrue(CowIssues.of(c, now).isEmpty())
    }

    @Test
    fun aPregnantCowWithARealProblemIsReported() {
        val c = cow("פרה", now - day) as Mom
        c.mirroredHealthIssues = listOf("pregnant", "lameness")
        assertEquals(listOf("health_issue"), CowIssues.of(c, now))
    }

    //the mark "the mother was seen today and the calf was not" is worked out for the list when it is loaded; the calf then has this problem
    @Test
    fun calfWhoseMotherWasSeenButNotTheCalfIsReported() {
        val calf = cow("עגל", now - day, withMom = now - day)
        assertTrue(CowIssues.of(calf, now).isEmpty())
        calf.momSeenCalfNot = true
        assertEquals(listOf("calf_mom_seen"), CowIssues.of(calf, now))
    }

    @Test
    fun seenTodayIsTheSameCalendarDay() {
        val noon = java.util.Calendar.getInstance().apply { set(2026, 10, 19, 12, 0, 0) }.timeInMillis
        val morning = java.util.Calendar.getInstance().apply { set(2026, 10, 19, 6, 0, 0) }.timeInMillis
        val yesterday = java.util.Calendar.getInstance().apply { set(2026, 10, 18, 23, 0, 0) }.timeInMillis
        assertTrue(CowIssues.isSeenToday(cow("פרה", morning), noon))
        assertEquals(false, CowIssues.isSeenToday(cow("פרה", yesterday), noon))
        assertEquals(false, CowIssues.isSeenToday(cow("פרה", null), noon))
    }
}
