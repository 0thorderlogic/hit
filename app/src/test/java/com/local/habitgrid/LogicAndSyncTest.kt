package com.local.habitgrid

import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.GoalType
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.JsonCodec
import com.local.habitgrid.data.StreakUnit
import com.local.habitgrid.data.Sync
import com.local.habitgrid.data.entryKey
import com.local.habitgrid.logic.Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class LogicAndSyncTest {
    private val today = LocalDate.of(2026, 12, 23) // a Wednesday

    private fun habit(id: String = "h", updatedAt: Long = 1, block: Habit.() -> Habit = { this }) =
        Habit(id = id, name = id, startDate = today.minusDays(30), createdAt = 1, updatedAt = updatedAt).block()

    private fun days(vararg offsets: Long, amount: Double = 1.0) =
        offsets.associate { today.minusDays(it) to Entry("h", today.minusDays(it), amount, "", 1) }

    @Test
    fun dailyStreakIgnoresUnfinishedToday() {
        val s = Logic.computeStats(habit(), days(1, 2, 3, 5), today, DayOfWeek.MONDAY)
        assertEquals(3, s.current)
        assertEquals(3, s.longest)
        assertEquals(4, s.total)
    }

    @Test
    fun dailyStreakIncludesToday() {
        val s = Logic.computeStats(habit(), days(0, 1, 2), today, DayOfWeek.MONDAY)
        assertEquals(3, s.current)
    }

    @Test
    fun quitHabitCountsCleanDays() {
        val h = habit { copy(type = HabitType.QUIT, startDate = today.minusDays(9)) }
        val s = Logic.computeStats(h, days(4), today, DayOfWeek.MONDAY) // slip 4 days ago
        assertEquals(4, s.current) // days 3,2,1,0 clean
        assertEquals(5, s.longest) // days 9..5
        assertEquals(9, s.total)
    }

    @Test
    fun specificDaysSkipFreeDays() {
        // Mon, Wed, Fri only. Today is Wed 23rd: done Mon 21, Fri 18, Wed 16; nothing else.
        val mask = 0b0010101
        val h = habit { copy(goalType = GoalType.SPECIFIC_DAYS, weekdaysMask = mask, startDate = today.minusDays(7)) }
        val s = Logic.computeStats(h, days(2, 5, 7), today, DayOfWeek.MONDAY)
        assertEquals(3, s.current) // today (Wed) not done yet doesn't break it
    }

    @Test
    fun weeklyGoalStreakInWeeks() {
        val h = habit { copy(goalType = GoalType.TIMES_PER_WEEK, quota = 2, streakUnit = StreakUnit.PERIODS, startDate = today.minusDays(16)) }
        // Week of Mon Dec 7: Dec 7, 8 done. Week of Dec 14: Dec 15, 16 done. Current week (Dec 21): Dec 22 only.
        val s = Logic.computeStats(h, days(8, 7, 16, 15, 1), today, DayOfWeek.MONDAY)
        assertEquals(2, s.current)
        assertEquals(1, s.periodDone)
    }

    @Test
    fun everyNDays() {
        val h = habit { copy(goalType = GoalType.EVERY_N_DAYS, intervalDays = 3) }
        val s = Logic.computeStats(h, days(10, 6, 3, 1), today, DayOfWeek.MONDAY)
        assertEquals(3, s.current) // 6 -> 3 -> 1 (10 -> 6 is a gap of 4)
    }

    @Test
    fun mergeKeepsNewestAndHonoursDeletes() {
        val a = AppData(
            habits = mapOf("h" to habit("h", 10), "x" to habit("x", 5)),
            entries = mapOf(entryKey("h", today) to Entry("h", today, 1.0, "", 10)),
        )
        val b = AppData(
            habits = mapOf("h" to habit("h", 20) { copy(name = "renamed") }),
            entries = mapOf(entryKey("h", today) to Entry("h", today, 0.0, "", 30)),
            tombstones = mapOf("habit:x" to 6L),
        )
        val m = Sync.merge(a, b)
        assertEquals("renamed", m.habits["h"]!!.name)
        assertFalse("x" in m.habits)
        assertEquals(0.0, m.entries[entryKey("h", today)]!!.amount, 0.0)
        assertEquals(m, Sync.merge(m, b)) // idempotent
    }

    @Test
    fun jsonRoundTrip() {
        val d = AppData(
            habits = mapOf("h" to habit { copy(categoryIds = listOf("c")) }),
            entries = mapOf(entryKey("h", today) to Entry("h", today, 2.5, "note", 3)),
            tombstones = mapOf("habit:z" to 9L),
        )
        val back = JsonCodec.decode(JsonCodec.encode(d))
        assertEquals(d.habits, back.habits)
        assertEquals(d.entries, back.entries)
        assertEquals(d.tombstones, back.tombstones)
        assertTrue(runCatching { JsonCodec.decode("{\"foo\":1}") }.isFailure)
    }
}
