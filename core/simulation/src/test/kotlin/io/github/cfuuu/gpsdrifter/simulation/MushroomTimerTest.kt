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
    fun leadAddsRemindersInTimeOrder() {
        val end = 600_000L
        val lead = 60_000L
        val kinds = MushroomTimeline.events(end, respawn, lead).map { it.event }
        assertEquals(
            listOf(
                MushroomEvent.BATTLE_SOON,
                MushroomEvent.BATTLE_END,
                MushroomEvent.RESPAWN_SOON,
                MushroomEvent.RESPAWN
            ),
            kinds
        )
        assertEquals(TimedEvent(MushroomEvent.BATTLE_SOON, end - lead), MushroomTimeline.next(end, respawn, 0L, lead))
        assertEquals(2, MushroomTimeline.events(end, respawn, 0L).size)
    }

    @Test
    fun reminderSkippedWhenLessTimeLeftThanLead() {
        // 標記已打（戰鬥結束 = 現在），提前 10 分鐘但重生只要 5 分鐘：兩個提醒都已過去，直接等重生。
        val now = 1_000_000L
        val next = MushroomTimeline.next(now, respawn, now, 10 * 60_000L)
        assertEquals(TimedEvent(MushroomEvent.RESPAWN, now + respawn), next)
        // 提前 1 分鐘：先提醒重生前。
        val soon = MushroomTimeline.next(now, respawn, now, 60_000L)
        assertEquals(TimedEvent(MushroomEvent.RESPAWN_SOON, now + respawn - 60_000L), soon)
    }

    @Test
    fun leadLongerThanRespawnComesBeforeBattleEnd() {
        val end = 3_600_000L
        val kinds = MushroomTimeline.events(end, respawn, 10 * 60_000L).map { it.event }
        assertEquals(
            listOf(
                MushroomEvent.BATTLE_SOON,
                MushroomEvent.RESPAWN_SOON,
                MushroomEvent.BATTLE_END,
                MushroomEvent.RESPAWN
            ),
            kinds
        )
    }

    @Test
    fun reminderMinutesRoundUpAndSkipStale() {
        val end = 600_000L
        assertEquals(1, MushroomTimeline.reminderMinutes(MushroomEvent.BATTLE_SOON, end, respawn, end - 60_000L))
        assertEquals(2, MushroomTimeline.reminderMinutes(MushroomEvent.BATTLE_SOON, end, respawn, end - 61_000L))
        assertEquals(5, MushroomTimeline.reminderMinutes(MushroomEvent.RESPAWN_SOON, end, respawn, end))
        // 鬧鐘延後到戰鬥已結束：不再提醒。
        assertNull(MushroomTimeline.reminderMinutes(MushroomEvent.BATTLE_SOON, end, respawn, end))
        assertNull(MushroomTimeline.reminderMinutes(MushroomEvent.RESPAWN, end, respawn, end))
    }

    @Test
    fun dueOfMapsRemindersToTheirEvent() {
        assertEquals(MushroomEvent.BATTLE_END, MushroomTimeline.dueOf(MushroomEvent.BATTLE_SOON))
        assertEquals(MushroomEvent.RESPAWN, MushroomTimeline.dueOf(MushroomEvent.RESPAWN_SOON))
        assertEquals(MushroomEvent.RESPAWN, MushroomTimeline.dueOf(MushroomEvent.RESPAWN))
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
