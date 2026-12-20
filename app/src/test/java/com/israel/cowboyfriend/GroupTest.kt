package com.israel.cowboyfriend

import com.israel.cowboyfriend.UI.CowFilter
import com.israel.cowboyfriend.UI.GroupChoice
import com.israel.cowboyfriend.UI.groups.GroupSelection
import com.israel.cowboyfriend.classes.Cow
import com.israel.cowboyfriend.classes.CowGroup
import com.israel.cowboyfriend.classes.GroupHistory
import com.israel.cowboyfriend.classes.GroupLogKind
import com.israel.cowboyfriend.classes.GroupLogRow
import com.israel.cowboyfriend.classes.GroupRules
import com.israel.cowboyfriend.classes.GroupUndo
import com.israel.cowboyfriend.classes.PastureLife
import com.israel.cowboyfriend.classes.Place
import com.israel.cowboyfriend.global.CowLabels
import com.israel.cowboyfriend.global.serverKey
import com.israel.cowboyfriend.offline.CowGroupLink
import com.israel.cowboyfriend.offline.CowJson
import com.israel.cowboyfriend.offline.GroupSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** the groups of animals: where an animal grazes, what a move does, and the choice of the animals of a group */
class GroupTest {

    private fun animal(id: Int, type: Int, group: String? = null, area: String? = null): Cow =
        Cow.create(id, null, null, null, "a@b.c", null, null, null, null, null, CowLabels.storedType(type), null, null).also {
            it.id = id
            it.groupId = group
            it.pastureId = area
        }

    private val north = CowGroup(id = "g-1", name = "North", pastureId = "area-north")
    private val bare = CowGroup(id = "g-2", name = "Bare")

    @Test
    fun anAnimalGrazesWhereItsGroupIsUnlessItIsApart() {
        val member = animal(1, CowLabels.TYPE_COW, "g-1")
        assertEquals("area-north", GroupRules.pastureOf(member, north))
        assertFalse(GroupRules.isApart(member, north))
        member.pastureId = "area-pen"
        assertEquals("area-pen", GroupRules.pastureOf(member, north))
        assertTrue(GroupRules.isApart(member, north))
        //its own area is the one of the group, or the group has none: not apart
        member.pastureId = "area-north"
        assertFalse(GroupRules.isApart(member, north))
        assertFalse(GroupRules.isApart(member, bare))
        assertFalse(GroupRules.isApart(member, null))
    }

    @Test
    fun aMoveTakesTheAreaOfTheNewGroupAndOtherwiseTheAnimalStays() {
        //into a group with an area: its own area goes
        assertNull(GroupRules.areaAfterMove("area-pen", null, north))
        //out of a group (or into one without an area): it stays where it was, also when that was only the area of the old group
        assertEquals("area-north", GroupRules.areaAfterMove(null, north, null))
        assertEquals("area-north", GroupRules.areaAfterMove(null, north, bare))
        assertEquals("area-pen", GroupRules.areaAfterMove("area-pen", north, null))
        assertNull(GroupRules.areaAfterMove(null, bare, null))
    }

    @Test
    fun aGroupThatMovesTakesItsAnimalsAndAnAnimalThatWasApartStaysApart() {
        //the first area of a group takes everybody there
        assertNull(GroupRules.areaAfterGroupMove("area-pen", null, "area-north"))
        //a later move: those without an own area follow, an animal that is apart stays, and one that the group came to is not apart any more
        assertNull(GroupRules.areaAfterGroupMove(null, "area-north", "area-south"))
        assertEquals("area-pen", GroupRules.areaAfterGroupMove("area-pen", "area-north", "area-south"))
        assertNull(GroupRules.areaAfterGroupMove("area-south", "area-north", "area-south"))
        //a group that loses its area leaves its animals where they were
        assertEquals("area-north", GroupRules.areaAfterGroupMove(null, "area-north", null))
        assertEquals("area-pen", GroupRules.areaAfterGroupMove("area-pen", "area-north", null))
    }

    @Test
    fun theAnimalsThatAreApartComeAlongOnlyWhenAsked() {
        assertEquals("area-pen", GroupRules.areaAfterGroupMove("area-pen", "area-north", "area-south"))
        assertNull(GroupRules.areaAfterGroupMove("area-pen", "area-north", "area-south", bringApart = true))
        val south = CowGroup(id = "g-3", name = "South", pastureId = "area-south")
        val apart = animal(1, CowLabels.TYPE_COW, "g-1", "area-pen")
        val member = animal(2, CowLabels.TYPE_COW, "g-1")
        //a merge: a member goes to the area of the new group, one that is apart stays unless asked, or when the new group is where it already is
        assertNull(GroupRules.areaAfterMerge(member, north, south, false))
        assertEquals("area-pen", GroupRules.areaAfterMerge(apart, north, south, false))
        assertNull(GroupRules.areaAfterMerge(apart, north, south, true))
        assertNull(GroupRules.areaAfterMerge(apart, north, south.copy(pastureId = "area-pen"), false))
        //into a group without an area everybody stays where it was
        assertEquals("area-north", GroupRules.areaAfterMerge(member, north, bare, false))
        assertEquals("area-pen", GroupRules.areaAfterMerge(apart, north, bare, true))
    }

    @Test
    fun anUndoTakesBackOnlyWhatStillIsAsTheChangeLeftIt() {
        val moved = north.copy(pastureId = "area-south")
        val undo = GroupUndo.of(
            "moved", mapOf(1 to Place("g-1", null), 2 to Place("g-1", "area-pen"), 3 to Place(null, null)),
            mapOf(1 to Place("g-2", null), 2 to Place("g-2", "area-pen"), 3 to Place(null, null)),
            listOf(north, bare), listOf(moved, bare)
        )!!
        assertEquals(listOf(1, 2), undo.animals.map { it.id })
        //animal 2 was changed since: only animal 1 goes back
        val now = mapOf(1 to Place("g-2", null), 2 to Place("g-9", "area-pen"))
        assertEquals(listOf(1), undo.animalsToRestore { now[it] }.map { it.id })
        assertEquals(listOf("area-north"), undo.groupsToRestore(listOf(moved, bare), "now").map { it.pastureId })
        //the group was changed since: it stays
        assertTrue(undo.groupsToRestore(listOf(moved.copy(name = "Other"), bare), "now").isEmpty())
    }

    @Test
    fun aNewGroupIsRemovedByTheUndoAndASmallChangeIsNotKept() {
        val made = GroupUndo.of("made", mapOf(1 to Place(null, null)), mapOf(1 to Place("g-2", null)), emptyList(), listOf(bare))!!
        assertTrue(made.groupsToRestore(listOf(bare), "now").single().archived)
        //a new empty group, and a new name, are not worth an undo; a removal is
        assertNull(GroupUndo.of("made", emptyMap(), emptyMap(), emptyList(), listOf(bare)))
        assertNull(GroupUndo.of("renamed", emptyMap(), emptyMap(), listOf(bare), listOf(bare.copy(name = "Other"))))
        val removed = GroupUndo.of("removed", emptyMap(), emptyMap(), listOf(bare), listOf(bare.copy(archived = true)))!!
        assertFalse(removed.groupsToRestore(listOf(bare.copy(archived = true)), "now").single().archived)
    }

    //the history: animals that moved together are one entry, a group is made before its animals come, and one group shows only its own lines
    @Test
    fun theHistoryJoinsTheAnimalsThatMovedTogether() {
        val minute = 60_000L
        fun move(id: Int, to: String?, from: String?, at: Long) = GroupLogRow(GroupLogKind.ANIMAL, at, to, from, id)
        val rows = listOf(
            move(1, "g-1", null, 10 * minute), move(2, "g-1", null, 10 * minute + 5), move(3, "g-2", "g-1", 20 * minute),
            GroupLogRow(GroupLogKind.CREATED, 10 * minute, "g-1"), GroupLogRow(GroupLogKind.CREATED, 5 * minute, "g-2")
        )
        val all = GroupHistory.build(rows)
        assertEquals(listOf(GroupLogKind.ANIMAL, GroupLogKind.ANIMAL, GroupLogKind.CREATED, GroupLogKind.CREATED), all.map { it.kind })
        assertEquals(listOf(listOf(3), listOf(1, 2), emptyList(), emptyList()), all.map { it.animals })
        //the group g-2: the animal that came into it and its making
        assertEquals(listOf(20 * minute, 5 * minute), GroupHistory.build(rows, "g-2").map { it.at })
        assertEquals(GroupLogKind.RESTORED, GroupLogKind.fromStored("restored"))
        assertNull(GroupLogKind.fromStored("other"))
    }

    //the map: a group is counted where it is stationed, and an animal that is apart, without a group or in a group without an area is there by itself
    @Test
    fun theMapKnowsWhoIsInAnArea() {
        val member = animal(1, CowLabels.TYPE_COW, "g-1")
        val apart = animal(2, CowLabels.TYPE_COW, "g-1", "area-pen")
        val single = animal(3, CowLabels.TYPE_COW, null, "area-north")
        val bareMember = animal(4, CowLabels.TYPE_COW, "g-2", "area-north")
        val dead = animal(5, CowLabels.TYPE_COW, "g-1").also { it.isCorpse = true }
        val cows = listOf(member, apart, single, bareMember, dead)
        val north = PastureLife.of("area-north", cows, listOf(this.north, bare))
        assertEquals(listOf("g-1" to 1), north.groups.map { it.first.id to it.second })
        assertEquals(listOf(3, 4), north.alone.map { it.id })
        val pen = PastureLife.of("area-pen", cows, listOf(this.north, bare))
        assertTrue(pen.groups.isEmpty())
        assertEquals(listOf(2), pen.alone.map { it.id })
    }

    @Test
    fun aNameIsTakenOnlyByAnotherGroupInUse() {
        val groups = listOf(north, bare.copy(archived = true))
        assertTrue(GroupRules.nameTaken(groups, " north ", null))
        assertFalse(GroupRules.nameTaken(groups, "North", "g-1"))
        assertFalse(GroupRules.nameTaken(groups, "Bare", null))
    }

    //a herd: a nursing mother (1) with her calf (2), a heifer (3) that is a member already, and a bull (4) of another group
    private fun herd(): List<Cow> {
        val mother = animal(1, CowLabels.TYPE_COW).also { it.isNursing = true }
        val calf = animal(2, CowLabels.TYPE_CALF).also { it.momId = 1 }
        return listOf(mother, calf, animal(3, CowLabels.TYPE_HEIFER, "g-1"), animal(4, CowLabels.TYPE_BULL, "g-2"))
    }

    private fun GroupSelection.ids(): List<Int?> = chosen().map { it.id }

    @Test
    fun aFilterAndTheSearchOnlyShowAndDoNotChoose() {
        val selection = GroupSelection(herd(), setOf(3))
        assertEquals(listOf(1, 2, 3, 4), selection.shown(null, "").map { it.id })
        assertEquals(listOf(1), selection.shown(CowFilter.NURSING, "").map { it.id })
        assertTrue(selection.shown(CowFilter.PREGNANT, "").isEmpty())
        assertTrue(selection.shown(CowFilter.NURSING, "no such number").isEmpty())
        assertEquals(listOf(3), selection.ids())
    }

    @Test
    fun aNumberIsFoundWhateverTheFilterIsAndWhatWasAddedStaysFirst() {
        val animals = herd()
        listOf(13, 130, 25, 25).forEachIndexed { i, number -> animals[i].number = number }
        val selection = GroupSelection(animals, setOf(3))
        //the exact number is first, also when the filter does not show it
        assertEquals(listOf(1, 2), selection.shown(CowFilter.PREGNANT, "13").map { it.id })
        assertEquals(1, selection.meantBy("13")?.id)
        assertEquals(2, selection.meantBy("130")?.id)
        //two animals with the same number, or nothing typed: it is not clear which one
        assertEquals(null, selection.meantBy("25"))
        assertEquals(null, selection.meantBy(""))
        assertTrue(!selection.isChanged())
        selection.add(animals[0])
        selection.add(animals[3])
        //adding again does not take it out
        selection.add(animals[0])
        assertEquals(listOf(4, 1, 3), selection.ids())
        assertTrue(selection.isChanged())
        selection.toggle(animals[0])
        selection.toggle(animals[3])
        assertEquals(listOf(3), selection.ids())
        assertTrue(!selection.isChanged())
    }

    @Test
    fun markAllChoosesTheShownOnesOnlyAndCanBeTakenBack() {
        val selection = GroupSelection(herd(), setOf(3))
        val shown = selection.shown(CowFilter.NURSING, "")
        selection.setAll(shown, true)
        assertEquals(listOf(1, 3), selection.ids())
        //the calf of the marked mother is offered to follow her
        assertEquals(listOf(2), selection.plan("g-1").calvesToJoin.map { it.id })
        selection.setAll(shown, false)
        assertEquals(listOf(3), selection.ids())
        assertTrue(selection.plan("g-1").join.isEmpty())
    }

    @Test
    fun aSaveKnowsWhoJoinsWhoLeavesAndWhichCalvesWouldBeSeparated() {
        val animals = herd()
        val selection = GroupSelection(animals, setOf(3))
        selection.toggle(animals[0])
        selection.toggle(animals[2])
        selection.toggle(animals[3])
        val plan = selection.plan("g-1")
        assertEquals(listOf(1, 4), plan.join.map { it.id })
        assertEquals(listOf(3), plan.leave.map { it.id })
        assertEquals(1, plan.fromOtherGroup)
        assertEquals(listOf(2), plan.calvesToJoin.map { it.id })
        //a calf that the user took out by hand is not offered to follow
        selection.toggle(animals[1])
        selection.toggle(animals[1])
        assertTrue(selection.plan("g-1").calvesToJoin.isEmpty())
    }

    @Test
    fun theListIsFilteredByTheChosenGroupAndByNoGroup() {
        val animals = herd()
        GroupChoice.known = setOf("g-1", "g-2")
        GroupChoice.id = null
        assertTrue(animals.none { CowFilter.GROUP.matches(it) })
        GroupChoice.id = "g-1"
        assertEquals(listOf(3), animals.filter { CowFilter.GROUP.matches(it) }.map { it.id })
        GroupChoice.id = GroupChoice.NONE
        assertEquals(listOf(1, 2), animals.filter { CowFilter.GROUP.matches(it) }.map { it.id })
        GroupChoice.id = null
    }

    @Test
    fun theGroupIsKeptOnThePhoneAndAnEmptyAreaIsWrittenToTheServer() {
        val cow = animal(1, CowLabels.TYPE_COW)
        val before = cow.serverKey()
        cow.groupId = "g-1"
        assertNotEquals(before, cow.serverKey())
        assertEquals("g-1", CowJson.fromJson(CowJson.toJson(cow)).groupId)
        assertTrue(GroupSync.json.encodeToString(CowGroup.serializer(), bare).contains("\"pasture_id\":null"))
        assertTrue(CowGroupLink.isMissingColumn(Exception("Could not find the 'group_since' column of 'CowDetails' in the schema cache")))
    }
}
