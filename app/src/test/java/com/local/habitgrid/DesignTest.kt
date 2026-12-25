package com.local.habitgrid

import com.local.habitgrid.art.EmojiSearch
import com.local.habitgrid.art.Hues
import com.local.habitgrid.art.Sound
import com.local.habitgrid.art.animalSound
import com.local.habitgrid.art.contrast
import com.local.habitgrid.art.hue
import com.local.habitgrid.art.isLetterIcon
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.GoalType
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.JsonCodec
import com.local.habitgrid.data.Settings
import com.local.habitgrid.logic.Logic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import com.local.habitgrid.data.TrackKind
import java.time.LocalDate
import java.time.LocalTime

class DesignTest {
    private val today = LocalDate.of(2026, 12, 24) // a Thursday
    private fun habit(id: String, goal: GoalType = GoalType.DAILY, type: HabitType = HabitType.BUILD) =
        Habit(id = id, name = id, goalType = goal, type = type, startDate = today.minusDays(30), createdAt = 1, updatedAt = 1)
    private fun done(id: String, vararg ago: Long) = id to ago.associate { today.minusDays(it) to Entry(id, today.minusDays(it), 1.0, "", 1) }

    @Test fun allTailwindFamiliesUse500OnDarkAnd600OnLight() {
        assertEquals(22, Hues.map { it.key }.toSet().size)
        Hues.forEach {
            assertEquals(it.c500, tone(it.key, true).base)
            assertEquals(it.c600, tone(it.key, false).base)
            for (dark in listOf(true, false)) tone(it.key, dark).let { t -> assertTrue("${it.key} $dark", contrast(t.ink, t.base) >= 3.0) }
        }
        assertEquals("green", hue("no-such-colour").key)
    }

    @Test fun todayIgnoresRestDaysButCountsThemWhenDone() {
        val habits = listOf(habit("a"), habit("gym", GoalType.TIMES_PER_WEEK), habit("quit", type = HabitType.QUIT))
        assertEquals(1 to 1, Logic.todayProgress(habits, mapOf(done("a", 0)), today))
        assertEquals(2 to 2, Logic.todayProgress(habits, mapOf(done("a", 0), done("gym", 0)), today))
        val every3 = listOf(habit("w", GoalType.EVERY_N_DAYS).copy(intervalDays = 3))
        assertEquals(0 to 0, Logic.todayProgress(every3, mapOf(done("w", 1)), today))
        assertEquals(0 to 1, Logic.todayProgress(every3, mapOf(done("w", 3)), today))
    }

    @Test fun overallStreakJoinsHabitsAndForgivesToday() {
        val habits = listOf(habit("a"), habit("b"))
        assertEquals(3, Logic.overallStreak(habits, mapOf(done("a", 1, 3), done("b", 2)), today))
        assertEquals(0, Logic.overallStreak(habits, mapOf(done("a", 2)), today))
    }

    @Test fun emojiSearchAndLetters() {
        val all = File("src/main/res/raw/emoji.txt").useLines { EmojiSearch.parse(it) }
        assertTrue(all.size > 1500)
        assertTrue("🎸" in EmojiSearch.find(all, "music"))
        assertEquals("R", EmojiSearch.find(all, "r").first())
        assertTrue(EmojiSearch.find(all, "zzqx").isEmpty())
        assertEquals(listOf("🦷"), EmojiSearch.find(all, "🦷"))
        assertTrue(isLetterIcon("R")); assertTrue(isLetterIcon("7")); assertFalse(isLetterIcon("🎸")); assertFalse(isLetterIcon("AB"))
    }

    @Test fun newSettingsSurviveAndOldFilesStillOpen() {
        val s = Settings(tintedIcons = false, sound = false, haptics = false)
        assertEquals(s, JsonCodec.decode(JsonCodec.encode(AppData(settings = s))).settings)
        assertTrue(JsonCodec.decode("""{"format":"habitgrid-sync","version":1,"habits":[],"settings":{}}""").settings.tintedIcons)
        assertTrue("\"format\": \"hit-sync\"" in JsonCodec.encode(AppData()))
    }

    @Test fun onlyDogsAndCatsSpeak() {
        // With and without the invisible "show as emoji" mark that some of them carry.
        for (d in listOf("🐶", "🐕", "🐕\uFE0F", "🦮", "🐕‍🦺", "🐩")) assertEquals(Sound.WOOF, animalSound(d))
        for (c in listOf("🐱", "🐈", "🐈\uFE0F", "🐈‍⬛", "😺")) assertEquals(Sound.MEOW, animalSound(c))
        for (x in listOf("🐺", "🦁", "🐾", "🏃", "D", "")) assertEquals(null, animalSound(x))
        val off = Settings(animalSounds = false)
        assertEquals(off, JsonCodec.decode(JsonCodec.encode(AppData(settings = off))).settings)
    }

    @Test fun timeLockOpensOnTimeAndNeverBlocksUndo() {
        val h = habit("a").copy(opensAt = 21 * 60)
        assertTrue(Logic.isLocked(h, 0.0, LocalTime.of(20, 59)))
        assertFalse(Logic.isLocked(h, 0.0, LocalTime.of(21, 0)))
        assertFalse(Logic.isLocked(h, 1.0, LocalTime.of(9, 0)))
        assertFalse(Logic.isLocked(habit("b"), 0.0, LocalTime.of(0, 0)))
        val back = JsonCodec.decode(JsonCodec.encode(AppData(habits = mapOf("a" to h, "b" to habit("b")))))
        assertEquals(21 * 60, back.habits["a"]!!.opensAt)
        assertEquals(null, back.habits["b"]!!.opensAt)
    }

    @Test fun phraseGuardsOnlyMissedPastDays() {
        val h = habit("a"); val y = today.minusDays(1)
        assertTrue(Logic.needsPhrase(h, y, today, 0.0, 1.0))
        assertFalse(Logic.needsPhrase(h, today, today, 0.0, 1.0))
        assertFalse(Logic.needsPhrase(h, y, today, 1.0, 0.0))
        val count = h.copy(kind = TrackKind.COUNT, target = 3.0)
        assertFalse(Logic.needsPhrase(count, y, today, 1.0, 2.0))
        assertTrue(Logic.needsPhrase(count, y, today, 2.0, 3.0))
        val quit = habit("q", type = HabitType.QUIT)
        assertFalse(Logic.needsPhrase(quit, y, today, 0.0, 1.0)) // owning up to a slip is free
        assertTrue(Logic.needsPhrase(quit, y, today, 1.0, 0.0))
        assertTrue(Logic.saysPhrase("i really did ")); assertTrue(Logic.saysPhrase("\"i really did\""))
        listOf("I really did", "i really  did", "i did", "").forEach { assertFalse(it, Logic.saysPhrase(it)) }
    }

    @Test fun last30UsesWhatTheHabitAsksFor() {
        val days = done("a", *(1L..15L).toList().toLongArray()).second
        assertEquals(15 to 29, Logic.last30(habit("a"), days, today))
        assertEquals(15 to 13, Logic.last30(habit("a", GoalType.TIMES_PER_WEEK), days, today))
        assertEquals(0 to 0, Logic.last30(habit("a").copy(startDate = today), emptyMap(), today))
    }

    @Test fun checkInListsOnlyWhatIsDueAndUndone() {
        val habits = listOf(habit("a"), habit("b"), habit("gym", GoalType.TIMES_PER_WEEK), habit("quit", type = HabitType.QUIT), habit("old").copy(archived = true))
        assertEquals(listOf("b"), Logic.leftToday(habits, mapOf(done("a", 0)), today).map { it.id })
        assertTrue(Logic.leftToday(habits, mapOf(done("a", 0), done("b", 0)), today).isEmpty())
    }

    @Test fun checkInIsOffByDefaultAndSurvivesSaving() {
        assertEquals(null, JsonCodec.decode(JsonCodec.encode(AppData())).settings.checkInAt)
        assertEquals(1200, JsonCodec.decode(JsonCodec.encode(AppData(settings = Settings(checkInAt = 1200)))).settings.checkInAt)
    }
}
