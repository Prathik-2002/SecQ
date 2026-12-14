package com.secq.app.security

/**
 * Brute-force lockout timing that cannot be skipped by changing the phone's clock.
 *
 * The lockout is measured on the monotonic "time since boot" clock, which the user cannot set.
 * That clock restarts at every boot, so the boot count is stored too; after a reboot the lockout
 * simply starts over with its full length rather than trusting a stale timestamp.
 */
object Lockout {

    /** What is stored for an active lockout. A [durationMillis] of 0 means no lockout. */
    data class State(val startElapsed: Long, val bootCount: Int, val durationMillis: Long)

    /** Result of a check: time left, and a new [State] to store if it had to restart. */
    data class Check(val remainingMillis: Long, val restarted: State?)

    fun start(durationMillis: Long, nowElapsed: Long, bootCount: Int) =
        State(nowElapsed, bootCount, durationMillis.coerceAtLeast(0))

    fun check(state: State, nowElapsed: Long, bootCount: Int): Check {
        if (state.durationMillis <= 0) return Check(0, null)
        // Rebooted (or the stored values make no sense): start the full lockout again.
        if (state.bootCount != bootCount || nowElapsed < state.startElapsed) {
            val restarted = start(state.durationMillis, nowElapsed, bootCount)
            return Check(restarted.durationMillis, restarted)
        }
        val left = state.startElapsed + state.durationMillis - nowElapsed
        return Check(left.coerceIn(0, state.durationMillis), null)
    }
}
