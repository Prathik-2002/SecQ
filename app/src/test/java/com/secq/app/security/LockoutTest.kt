package com.secq.app.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LockoutTest {
    private val boot = 7

    @Test
    fun noLockoutMeansNoWait() {
        val check = Lockout.check(Lockout.State(0, 0, 0), nowElapsed = 50_000, bootCount = boot)
        assertEquals(0, check.remainingMillis)
        assertNull(check.restarted)
    }

    @Test
    fun countsDownOnTheBootClock() {
        val state = Lockout.start(30_000, nowElapsed = 100_000, bootCount = boot)
        assertEquals(30_000, Lockout.check(state, 100_000, boot).remainingMillis)
        assertEquals(20_000, Lockout.check(state, 110_000, boot).remainingMillis)
        assertEquals(0, Lockout.check(state, 130_000, boot).remainingMillis)
        assertEquals(0, Lockout.check(state, 999_999, boot).remainingMillis)
    }

    @Test
    fun rebootRestartsTheLockoutInsteadOfEndingIt() {
        val state = Lockout.start(300_000, nowElapsed = 5_000_000, bootCount = boot)
        // After a reboot the boot clock is small again; that must not skip the lockout.
        val check = Lockout.check(state, nowElapsed = 20_000, bootCount = boot + 1)
        assertEquals(300_000, check.remainingMillis)
        assertNotNull(check.restarted)
        val restarted = check.restarted!!
        assertEquals(boot + 1, restarted.bootCount)
        assertEquals(20_000, restarted.startElapsed)
        assertEquals(100_000, Lockout.check(restarted, 220_000, boot + 1).remainingMillis)
    }

    @Test
    fun clockGoingBackwardsRestartsTheLockout() {
        val state = Lockout.start(30_000, nowElapsed = 100_000, bootCount = boot)
        assertEquals(30_000, Lockout.check(state, 50_000, boot).remainingMillis)
    }

    @Test
    fun remainingNeverExceedsTheDuration() {
        val state = Lockout.State(startElapsed = 100_000, bootCount = boot, durationMillis = 30_000)
        assertEquals(30_000, Lockout.check(state, 100_000, boot).remainingMillis)
    }
}
