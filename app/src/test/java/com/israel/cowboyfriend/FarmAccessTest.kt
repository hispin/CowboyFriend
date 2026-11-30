package com.israel.cowboyfriend

import com.israel.cowboyfriend.classes.FarmAccess
import com.israel.cowboyfriend.classes.FarmMember
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

//the farm and the role of a user, and which animals he sees by them
class FarmAccessTest {

    private val me = "me@farm.test"
    private val other = "other@farm.test"

    private fun member(ranch: String, email: String, role: String, joined: Long? = 1L) = FarmMember(ranch, email, role, joined)

    private val owner = FarmAccess("farm-1", "owner")
    private val coordinator = FarmAccess("farm-1", "coordinator")
    private val cowboy = FarmAccess("farm-1", "cowboy")

    @Test
    fun theRoleIsTheOneOfTheRowOfTheUser() {
        val rows = listOf(member("farm-1", other, "owner"), member("farm-1", me, "coordinator"))
        assertEquals(coordinator, FarmAccess.choose(rows, me))
        //the letters of the e-mail do not matter
        assertEquals(coordinator, FarmAccess.choose(rows, "Me@Farm.Test"))
        assertNull(FarmAccess.choose(rows, "nobody@farm.test"))
        assertNull(FarmAccess.choose(emptyList(), me))
    }

    //the same choice as my_ranch_id() of the server: a farm that the user owns first, then the one that was joined first
    @Test
    fun withTwoFarmsTheOwnedOneIsChosenAndThenTheOldest() {
        val rows = listOf(member("shared", me, "coordinator", 1L), member("mine", me, "owner", 5L))
        assertEquals("mine", FarmAccess.choose(rows, me)?.ranchId)
        val two = listOf(member("newer", me, "cowboy", 9L), member("older", me, "coordinator", 2L))
        assertEquals("older", FarmAccess.choose(two, me)?.ranchId)
    }

    @Test
    fun theOwnerAndTheCoordinatorSeeTheWholeHerd() {
        assertTrue(owner.seesWholeHerd)
        assertTrue(coordinator.seesWholeHerd)
        assertFalse(cowboy.seesWholeHerd)
        assertFalse(FarmAccess("farm-1", "something new").seesWholeHerd)
    }

    @Test
    fun theWholeHerdIsTheAnimalsOfTheFarm_whoeverAddedThem() {
        for (access in listOf(owner, coordinator)) {
            assertTrue(FarmAccess.includes(access, "farm-1", other, me))
            assertTrue(FarmAccess.includes(access, "farm-1", me, me))
            //another farm is not shown, also when the user added the animal there
            assertFalse(FarmAccess.includes(access, "farm-2", other, me))
            assertFalse(FarmAccess.includes(access, "farm-2", me, me))
        }
    }

    @Test
    fun anAnimalWithoutAFarmStaysWithTheOneWhoAddedIt() {
        assertTrue(FarmAccess.includes(owner, null, me, me))
        assertFalse(FarmAccess.includes(owner, null, other, me))
    }

    //a cowboy, and a user whose role is not known, see what they added (as before there were roles in the app)
    @Test
    fun everyoneElseSeesTheAnimalsHeAdded() {
        for (access in listOf(cowboy, null)) {
            assertTrue(FarmAccess.includes(access, "farm-1", me, me))
            assertTrue(FarmAccess.includes(access, "farm-1", "ME@farm.test", me))
            assertFalse(FarmAccess.includes(access, "farm-1", other, me))
            assertFalse(FarmAccess.includes(access, "farm-1", null, me))
        }
    }
}
