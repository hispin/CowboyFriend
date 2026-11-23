package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.global.CowQuery
import com.israel.cowboyfriend.global.VoiceMarkPlan
import com.israel.cowboyfriend.global.VoiceMarkPlan.Kind
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

//the voice marking of the grid: what happens to every spoken animal
class VoiceMarkPlanTest {

    private val now = 1_795_347_000_000L

    private fun born(year: Int): Long = Calendar.getInstance().apply { set(year, Calendar.MARCH, 10, 12, 0, 0) }.timeInMillis

    private fun cow(id: Int, number: Int, year: Int, type: String = "עגל", lastSeen: Long? = null, corpse: Boolean = false): Cow {
        val cow = Cow.create(number, null, null, null, "a@b.c", null, 32.9, 35.7, null, lastSeen, type, null, true)
        cow.id = id
        cow.created_at = born(year)
        cow.isCorpse = corpse
        return cow
    }

    private val herd = listOf(
        cow(1, 12, 2026),
        cow(2, 7, 2024, "פרה"),
        cow(3, 16, 2023, "פרה"),
        cow(4, 16, 2026),
        cow(5, 30, 2026, lastSeen = now),
        cow(6, 40, 2025, corpse = true)
    )

    @Test
    fun aSpokenAnimalIsMarked() {
        val plan = VoiceMarkPlan.of(listOf(CowQuery(12, 26), CowQuery(7, null)), herd, now)
        assertEquals(listOf(1, 2), plan.toMark.map { it.id })
        assertEquals(listOf(Kind.WILL_MARK, Kind.WILL_MARK), plan.rows.map { it.kind })
        assertEquals("12 ’26", plan.rows[0].name)
    }

    @Test
    fun aNumberOfSeveralAnimalsWithoutAYearIsNotGuessed() {
        val plan = VoiceMarkPlan.of(listOf(CowQuery(16, null)), herd, now)
        assertEquals(emptyList<Int?>(), plan.toMark.map { it.id })
        assertEquals(listOf(Kind.AMBIGUOUS), plan.rows.map { it.kind })
    }

    @Test
    fun theYearPicksOneOfSeveral() {
        val plan = VoiceMarkPlan.of(listOf(CowQuery(16, 23)), herd, now)
        assertEquals(listOf(3), plan.toMark.map { it.id })
    }

    @Test
    fun seenDeadAndMissingAnimalsAreNotMarked() {
        val plan = VoiceMarkPlan.of(listOf(CowQuery(30, null), CowQuery(40, null), CowQuery(99, null)), herd, now)
        assertEquals(emptyList<Int?>(), plan.toMark.map { it.id })
        assertEquals(listOf(Kind.ALREADY_SEEN, Kind.DEAD, Kind.MISSING), plan.rows.map { it.kind })
    }

    @Test
    fun theSameAnimalSaidTwiceIsMarkedOnce() {
        val plan = VoiceMarkPlan.of(listOf(CowQuery(12, 26), CowQuery(12, null)), herd, now)
        assertEquals(listOf(1), plan.toMark.map { it.id })
        assertEquals(1, plan.rows.size)
    }
}
