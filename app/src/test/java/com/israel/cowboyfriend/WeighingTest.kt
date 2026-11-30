package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.widget.OdometerSteps
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.Weighing
import com.israel.cowboyfriend.classes.WeighingKind
import com.israel.cowboyfriend.classes.Weighings
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.CowListMerge
import com.israel.cowboyfriend.global.displayKey
import com.israel.cowboyfriend.offline.CowJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** the weighings of the animals: the typed weight, the daily gain, what is kept on the phone and what stays when the server is read */
class WeighingTest {

    private val zone = ZoneId.of("Asia/Jerusalem")

    private fun day(year: Int, month: Int, dayOfMonth: Int, hour: Int = 12): Long =
        LocalDate.of(year, month, dayOfMonth).atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private fun weighing(id: String, kg: Double, at: Long, kind: WeighingKind = WeighingKind.REGULAR) =
        Weighing(id = id, animalId = 7, weighedAt = at, weightKg = kg, kind = kind)

    private fun calf(): Cow = Cow.create(
        90, null, null, null, "a@b.test", null, null, null, null, null, CowLabels.storedType(CowLabels.TYPE_CALF), null, false
    ).also { it.id = 7 }

    @Test
    fun parsesATypedWeight() {
        assertEquals(35.0, Weighings.parseKg("35")!!, 0.0)
        assertEquals(35.5, Weighings.parseKg(" 35,5 ")!!, 0.0)
        assertEquals(35.5, Weighings.parseKg("35.46")!!, 0.0)
        assertNull(Weighings.parseKg(""))
        assertNull(Weighings.parseKg(null))
        assertNull(Weighings.parseKg("abc"))
        assertNull(Weighings.parseKg("0"))
        assertNull(Weighings.parseKg("-4"))
        //the highest weight of the species of the app, and one above it
        val max = Weighings.MAX_KG.toInt()
        assertEquals(Weighings.MAX_KG, Weighings.parseKg("$max")!!, 0.0)
        assertNull(Weighings.parseKg("${max + 1}"))
        assertNull(Weighings.parseKg("NaN"))
    }

    @Test
    fun showsWholeKilogramsWithoutAPoint() {
        assertEquals("314", Weighings.kgText(314.0))
        assertEquals("35.5", Weighings.kgText(35.5))
    }

    //the odometer of a weight has four digits and stops at 5000
    @Test
    fun odometerNeverPassesItsHighestValue() {
        fun step(number: Int, tile: Int, delta: Int) = OdometerSteps.step(number, tile, delta, 4, 5000)
        //an ordinary step, and the wrap of a digit
        assertEquals(1300, step(300, 0, 1))
        assertEquals(309, step(300, 3, -1))
        //up: a step that would pass the highest value stops on it, and from there the first digit goes back to 0
        assertEquals(5000, step(4500, 0, 1))
        assertEquals(0, step(5000, 0, 1))
        assertEquals(5000, step(5000, 3, 1))
        //down from 0: the digit goes to the highest one that fits
        assertEquals(5000, step(0, 0, -1))
        assertEquals(4300, step(300, 0, -1))
        //without a lower highest value every digit goes around
        assertEquals(900, OdometerSteps.step(0, 0, -1, 3, 999))
    }

    @Test
    fun dailyGainCountsCalendarDays() {
        //the averages of a fattening pen: 314 kg and, 60 days later, 414 kg
        val first = weighing("1", 314.0, day(2026, 6, 25, 18))
        val second = weighing("2", 414.0, day(2026, 8, 24, 6))
        assertEquals(1.67, Weighings.dailyGain(first, second, zone)!!, 0.005)
        //a weight that went down is a negative gain
        assertEquals(-1.0, Weighings.dailyGain(weighing("1", 100.0, day(2026, 1, 1)), weighing("2", 98.0, day(2026, 1, 3)), zone)!!, 0.0001)
        //the same day, or the wrong order, has no gain
        assertNull(Weighings.dailyGain(first, weighing("3", 320.0, day(2026, 6, 25, 20)), zone))
        assertNull(Weighings.dailyGain(second, first, zone))
    }

    //the weighings of a fattening pen, from June to November: the summary goes from the first to the last, whatever the order of the list is
    @Test
    fun summaryFromTheFirstToTheLast() {
        val list = listOf(
            weighing("2", 414.0, day(2026, 8, 24)), weighing("4", 547.0, day(2026, 11, 23)),
            weighing("1", 314.0, day(2026, 6, 25)), weighing("3", 471.0, day(2026, 10, 7))
        )
        val summary = Weighings.summary(list, zone)!!
        assertEquals("1", summary.first.id)
        assertEquals("4", summary.last.id)
        assertEquals(233.0, summary.gain, 0.0)
        assertEquals(151L, summary.days)
        assertEquals(1.543, summary.dailyGain!!, 0.001)
        //one weighing has no summary; two of the same day have a gain but no gain a day
        assertNull(Weighings.summary(list.take(1), zone))
        val sameDay = Weighings.summary(listOf(weighing("a", 40.1, day(2026, 1, 1, 8)), weighing("b", 43.2, day(2026, 1, 1, 18))), zone)!!
        assertEquals(3.1, sameDay.gain, 0.0)
        assertNull(sameDay.dailyGain)
    }

    @Test
    fun newestFirstAndLatest() {
        val old = weighing("old", 40.0, day(2026, 1, 1))
        val new = weighing("new", 90.0, day(2026, 3, 1))
        assertEquals(listOf(new, old), Weighings.newestFirst(listOf(old, new)))
        assertEquals(new, Weighings.latest(listOf(old, new)))
        assertNull(Weighings.latest(emptyList()))
    }

    @Test
    fun mergeKeepsWaitingAndDropsDeleted() {
        val onServer = listOf(weighing("a", 40.0, 1L), weighing("b", 50.0, 2L), weighing("c", 60.0, 3L))
        val waiting = listOf(weighing("b", 55.0, 2L), weighing("d", 70.0, 4L))
        val merged = Weighings.merge(onServer, waiting, setOf("c"))
        assertEquals(setOf("a", "b", "d"), merged.map { it.id }.toSet())
        assertEquals(55.0, merged.single { it.id == "b" }.weightKg, 0.0)
        assertEquals(3, merged.size)
    }

    @Test
    fun weighingsStayInTheJsonOfTheCow() {
        val cow = calf()
        cow.weighings = listOf(weighing("w1", 35.5, day(2026, 11, 1), WeighingKind.BIRTH))
        val read = CowJson.fromJson(CowJson.toJson(cow))
        assertEquals(cow.weighings, read.weighings)
    }

    @Test
    fun weighingsStayWhenTheTypeChanges() {
        val cow = calf()
        cow.weighings = listOf(weighing("w1", 35.0, 1L))
        assertEquals(cow.weighings, cow.convertTo(CowLabels.storedType(CowLabels.TYPE_HEIFER)).weighings)
    }

    @Test
    fun aRowFromTheServerDoesNotWipeTheWeighingsAndANewOneRedrawsTheCard() {
        val existing = calf()
        existing.weighings = listOf(weighing("w1", 35.0, 1L))
        val incoming = calf().also { it.comment = "changed on another phone" }
        val merged = CowListMerge.upsert(listOf(existing), incoming)!!
        assertEquals(existing.weighings, merged.single().weighings)

        val before = existing.displayKey()
        existing.weighings = listOf(weighing("w2", 40.0, 2L)) + existing.weighings
        assertNotEquals(before, existing.displayKey())
    }
}
