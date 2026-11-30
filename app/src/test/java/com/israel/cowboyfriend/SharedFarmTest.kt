package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.MapChange
import com.israel.cowboyfriend.classes.MapElement
import com.israel.cowboyfriend.offline.FarmData
import com.israel.cowboyfriend.offline.ServerPages
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

//the lists that are read from the server in pages, and the items of the map that the users of a farm share
class SharedFarmTest {

    //a server that has [rows] rows and gives at most [most] in one answer; the places that were asked for are collected
    private fun read(rows: Int, most: Int, size: Long, saysTotal: Boolean = true): Pair<List<Int>, Int> {
        val got = ArrayList<Int>()
        var requests = 0
        runBlocking {
            ServerPages.walk(size) { from, to ->
                requests++
                val page = (0 until rows).drop(from.toInt()).take(minOf(most, (to - from + 1).toInt()))
                got.addAll(page)
                ServerPages.Answer(page.size, if (saysTotal) rows.toLong() else null)
            }
        }
        return got to requests
    }

    @Test
    fun everyRowIsReadOnce_alsoWhenThereAreMoreThanOneAnswerHolds() {
        val (got, requests) = read(rows = 2500, most = 1000, size = 1000)
        assertEquals((0 until 2500).toList(), got)
        assertEquals(3, requests)
    }

    //the limit of the server may be lower than what is asked for: nothing is skipped
    @Test
    fun aServerThatGivesLessThanAskedIsReadToTheEnd() {
        val (got, requests) = read(rows = 1200, most = 500, size = 1000)
        assertEquals((0 until 1200).toList(), got)
        assertEquals(3, requests)
    }

    @Test
    fun aShortListNeedsOneRequest() {
        assertEquals(1, read(rows = 16, most = 1000, size = 1000).second)
        assertEquals(1, read(rows = 0, most = 1000, size = 1000).second)
        //exactly one full page
        assertEquals(1, read(rows = 1000, most = 1000, size = 1000).second)
    }

    @Test
    fun withoutATotalTheReadingEndsAtAnEmptyAnswer() {
        val (got, requests) = read(rows = 5, most = 2, size = 2, saysTotal = false)
        assertEquals((0 until 5).toList(), got)
        assertEquals(4, requests)
    }

    private val gate = MapElement("g", "gate", 1.0, 1.0)
    private val pen = MapElement("p", "pen", 2.0, 2.0)
    private val bones = MapElement("b", "bones", 3.0, 3.0)

    @Test
    fun aChangeHoldsWhatWasAddedMovedAndRemoved() {
        val moved = gate.copy(lat = 9.0)
        val change = MapChange.between(listOf(gate, pen), listOf(moved, bones))
        assertEquals(setOf("g", "b"), change.changed)
        assertEquals(setOf("p"), change.removed)
    }

    //another user added the bones and removed nothing: a change of this phone does not undo it
    @Test
    fun whatOthersAddedStays() {
        val phone = listOf(gate, pen)
        val change = MapChange.between(listOf(gate), phone)
        assertEquals(listOf(gate, bones, pen), change.applyTo(server = listOf(gate, bones), phone = phone))
    }

    //another user removed the pen: the phone still has it in its old list, and it does not come back
    @Test
    fun whatOthersRemovedDoesNotComeBack() {
        val phone = listOf(gate, pen, bones)
        val change = MapChange.between(listOf(gate, pen), phone)
        assertEquals(listOf(gate, bones), change.applyTo(server = listOf(gate), phone = phone))
    }

    @Test
    fun aRemovedItemIsRemovedFromTheSharedList() {
        val change = MapChange.between(listOf(gate, pen), listOf(gate))
        assertEquals(listOf(gate, bones), change.applyTo(server = listOf(gate, pen, bones), phone = listOf(gate)))
    }

    @Test
    fun twoChangesThatWaitBecomeOne() {
        val first = MapChange(changed = setOf("g", "p"), removed = setOf("b"))
        val second = MapChange(changed = setOf("b"), removed = setOf("p"))
        assertEquals(MapChange(changed = setOf("g", "b"), removed = setOf("p")), first.then(second))
    }

    @Test
    fun theChangeIsKeptWithTheWaitingSave() {
        val payload = JSONObject().put("elements", Json.encodeToString(listOf(gate)))
        FarmData.putChange(payload, MapChange(setOf("g"), setOf("p")))
        assertEquals(MapChange(setOf("g"), setOf("p")), FarmData.changeOf(payload))
        //a save that waits from an older version: its items are added, nothing is removed
        val old = JSONObject().put("elements", Json.encodeToString(listOf(gate, pen)))
        assertEquals(MapChange(setOf("g", "p"), emptySet()), FarmData.changeOf(old))
    }
}
