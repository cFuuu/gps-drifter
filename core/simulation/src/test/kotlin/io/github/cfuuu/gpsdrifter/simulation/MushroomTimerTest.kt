package io.github.cfuuu.gpsdrifter.simulation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MushroomTimerTest {
    private val respawn = 5 * 60_000L

    @Test
    fun phasesFollowBattleEndThenRespawn() {
        val end = 10_000L
        assertEquals(MushroomPhase.READY, MushroomTimeline.phase(null, respawn, 0L))
        assertEquals(MushroomPhase.BATTLE, MushroomTimeline.phase(end, respawn, end - 1))
        assertEquals(MushroomPhase.RESPAWNING, MushroomTimeline.phase(end, respawn, end))
        assertEquals(MushroomPhase.RESPAWNING, MushroomTimeline.phase(end, respawn, end + respawn - 1))
        assertEquals(MushroomPhase.READY, MushroomTimeline.phase(end, respawn, end + respawn))
    }

    @Test
    fun nextEventSkipsPastOnes() {
        val end = 10_000L
        assertEquals(TimedEvent(MushroomEvent.BATTLE_END, end), MushroomTimeline.next(end, respawn, 0L))
        assertEquals(TimedEvent(MushroomEvent.RESPAWN, end + respawn), MushroomTimeline.next(end, respawn, end))
        assertNull(MushroomTimeline.next(end, respawn, end + respawn))
        assertNull(MushroomTimeline.next(null, respawn, 0L))
    }

    @Test
    fun leadAddsRespawnReminderOnly() {
        val end = 600_000L
        val lead = 30_000L
        val kinds = MushroomTimeline.events(end, respawn, lead).map { it.event }
        assertEquals(listOf(MushroomEvent.BATTLE_END, MushroomEvent.RESPAWN_SOON, MushroomEvent.RESPAWN), kinds)
        // 戰鬥中：下一個仍是戰鬥結束（不再有戰鬥結束前提醒）。
        assertEquals(TimedEvent(MushroomEvent.BATTLE_END, end), MushroomTimeline.next(end, respawn, 0L, lead))
        assertEquals(
            TimedEvent(MushroomEvent.RESPAWN_SOON, end + respawn - lead),
            MushroomTimeline.next(end, respawn, end, lead)
        )
        assertEquals(2, MushroomTimeline.events(end, respawn, 0L).size)
    }

    @Test
    fun reminderSkippedWhenLessTimeLeftThanLead() {
        // 重生只剩 10 秒、提前 30 秒：提醒已過去，直接等重生。
        val end = 1_000_000L
        val now = end + respawn - 10_000L
        val next = MushroomTimeline.next(end, respawn, now, 30_000L)
        assertEquals(TimedEvent(MushroomEvent.RESPAWN, end + respawn), next)
    }

    @Test
    fun reminderSecondsRoundUpAndSkipStale() {
        val end = 600_000L
        val respawnAt = end + respawn
        val soon = MushroomEvent.RESPAWN_SOON
        assertEquals(30L, MushroomTimeline.reminderSeconds(soon, end, respawn, respawnAt - 30_000L))
        assertEquals(15L, MushroomTimeline.reminderSeconds(soon, end, respawn, respawnAt - 14_200L))
        // 鬧鐘延後到已經重生：不再提醒；不是提醒事件也不提醒。
        assertNull(MushroomTimeline.reminderSeconds(soon, end, respawn, respawnAt))
        assertNull(MushroomTimeline.reminderSeconds(MushroomEvent.BATTLE_END, end, respawn, end))
    }

    @Test
    fun parsesColonFormats() {
        assertEquals(ms(0, 12, 34), DurationText.parse("12:34"))
        assertEquals(ms(1, 2, 3), DurationText.parse("1:02:03"))
        assertEquals(ms(0, 5, 0), DurationText.parse("5"))
        assertEquals(ms(0, 12, 34), DurationText.parse(" １２：３４ "))
    }

    @Test
    fun parsesChineseUnits() {
        assertEquals(ms(0, 3, 4), DurationText.parse("3分4秒"))
        assertEquals(ms(1, 2, 0), DurationText.parse("1小時2分"))
        assertEquals(ms(0, 0, 45), DurationText.parse("45秒"))
        assertEquals(ms(0, 12, 0), DurationText.parse("12 分鐘"))
        assertEquals(ms(2, 0, 5), DurationText.parse("2h 5s"))
    }

    @Test
    fun rejectsInvalidInput() {
        listOf("", "abc", "12:60", "1:60:00", "0", "0:00", "25:00:00", "1:2:3:4", "分").forEach {
            assertNull(it, DurationText.parse(it))
        }
    }

    private fun ms(h: Long, m: Long, s: Long) = ((h * 60 + m) * 60 + s) * 1000
}
