package io.github.cfuuu.gpsdrifter.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StopConfirmGateTest {
    private var now = 1_000L
    private val gate = StopConfirmGate({ now }, windowMs = 10_000L)

    @Test
    fun stopsImmediatelyWhenNoConfirmNeeded() {
        assertTrue(gate.request(needsConfirm = false))
        assertFalse(gate.isArmed())
    }

    @Test
    fun firstRequestArmsAndSecondWithinWindowStops() {
        assertFalse(gate.request(needsConfirm = true))
        assertTrue(gate.isArmed())
        now += 9_999L
        assertTrue(gate.request(needsConfirm = true))
        assertFalse(gate.isArmed())
    }

    @Test
    fun expiredWindowAsksAgain() {
        assertFalse(gate.request(needsConfirm = true))
        now += 10_000L
        assertFalse(gate.isArmed())
        assertFalse(gate.request(needsConfirm = true))
        assertTrue(gate.isArmed())
    }

    @Test
    fun disarmCancelsConfirmation() {
        gate.request(needsConfirm = true)
        gate.disarm()
        assertFalse(gate.request(needsConfirm = true))
    }

    @Test
    fun confirmNoLongerNeededStopsEvenWhenArmed() {
        gate.request(needsConfirm = true)
        assertTrue(gate.request(needsConfirm = false))
        assertFalse(gate.isArmed())
    }

    @Test
    fun stopResetsSoNextStopAsksAgain() {
        gate.request(needsConfirm = true)
        assertTrue(gate.request(needsConfirm = true))
        assertFalse(gate.request(needsConfirm = true))
    }
}
