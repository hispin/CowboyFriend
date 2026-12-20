package com.israel.cowboyfriend

import com.israel.cowboyfriend.offline.LoginGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

//the login screen is never shown without a network to a user that logged in on the phone once, and nothing of the user is deleted
class LoginGuardTest {

    private val kv = HashMap<String, String?>()
    private var asked = 0
    private val guard = LoginGuard({ kv[it] }, { k, v -> kv[k] = v }) { asked++ }

    @Test
    fun refusedWithoutNetworkKeepsWorkingAndAsksWhenTheNetworkComesBack() {
        kv[LoginGuard.USER] = "a@b.c"
        guard.refused(signOut = false, online = false)
        assertEquals(0, asked)
        assertEquals("a@b.c", kv[LoginGuard.USER])
        guard.online()
        assertEquals(1, asked)
        assertEquals("a@b.c", kv[LoginGuard.USER])
    }

    @Test
    fun refusedWithNetworkAsksAtOnceAndKeepsTheUser() {
        kv[LoginGuard.USER] = "a@b.c"
        guard.refused(signOut = false, online = true)
        assertEquals(1, asked)
        assertEquals("a@b.c", kv[LoginGuard.USER])
        assertNotNull(kv[LoginGuard.REFUSED])
    }

    @Test
    fun aLoginAgainEndsTheAsking() {
        kv[LoginGuard.USER] = "a@b.c"
        guard.refused(signOut = false, online = false)
        guard.loggedIn()
        guard.online()
        assertEquals(0, asked)
    }

    @Test
    fun theNetworkAloneAsksNothing() {
        kv[LoginGuard.USER] = "a@b.c"
        guard.online()
        assertEquals(0, asked)
    }

    @Test
    fun aPhoneWithoutAUserIsNotTouched() {
        guard.refused(signOut = false, online = true)
        guard.online()
        assertEquals(0, asked)
        assertNull(kv[LoginGuard.REFUSED])
    }

    @Test
    fun aSignOutForgetsTheUser() {
        kv[LoginGuard.USER] = "a@b.c"
        guard.refused(signOut = true, online = false)
        assertEquals(1, asked)
        assertNull(kv[LoginGuard.USER])
    }
}
