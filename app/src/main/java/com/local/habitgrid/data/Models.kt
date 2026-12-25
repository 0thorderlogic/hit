package com.local.habitgrid.data

import java.time.DayOfWeek
import java.time.LocalDate

enum class HabitType { BUILD, QUIT }

/** How a day is logged: a single check, a count toward a goal, or an amount with a unit. */
enum class TrackKind { YES_NO, COUNT, MEASURE }

/** What tapping the check button does for count/measure habits. */
enum class TapMode { INCREMENT, MANUAL }

enum class GoalType { DAILY, SPECIFIC_DAYS, TIMES_PER_WEEK, TIMES_PER_MONTH, EVERY_N_DAYS }

/** For weekly/monthly goals: count the streak in done days, or in met periods. */
enum class StreakUnit { DAYS, PERIODS }

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Fonts the user can pick. PHONE is whatever the phone uses. */
enum class AppFont { NUNITO, INTER, FIRA_SANS, PHONE }

/** Bit 0 = Monday ... bit 6 = Sunday. */
const val ALL_DAYS_MASK = 0b1111111

fun maskHas(mask: Int, day: DayOfWeek): Boolean = (mask shr (day.value - 1)) and 1 == 1
fun maskToggle(mask: Int, day: DayOfWeek): Int = mask xor (1 shl (day.value - 1))

data class Habit(
    val id: String,
    val name: String,
    val description: String = "",
    val emoji: String = "✅",
    val color: String = "green",
    val archived: Boolean = false,
    val order: Int = 0,
    val type: HabitType = HabitType.BUILD,
    val kind: TrackKind = TrackKind.YES_NO,
    val unit: String = "",
    /** Daily goal for build habits, daily limit ("stay below") for quit habits. Ignored for YES_NO. */
    val target: Double = 1.0,
    val tapMode: TapMode = TapMode.INCREMENT,
    val goalType: GoalType = GoalType.DAILY,
    val weekdaysMask: Int = ALL_DAYS_MASK,
    /** Required days per week / month. */
    val quota: Int = 3,
    /** For EVERY_N_DAYS: check in at least once every N days. */
    val intervalDays: Int = 2,
    val streakUnit: StreakUnit = StreakUnit.PERIODS,
    /** 0 = no streak goal. */
    val streakGoal: Int = 0,
    /** First tracked day. Quit habits count clean days from here. */
    val startDate: LocalDate,
    val categoryIds: List<String> = emptyList(),
    /** Time lock: minutes after midnight before which today can't be marked done. Null = any time. */
    val opensAt: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
)

/** One habit on one day. An amount of 0 with an empty note means "nothing logged". */
data class Entry(
    val habitId: String,
    val date: LocalDate,
    val amount: Double,
    val note: String = "",
    val updatedAt: Long,
) {
    val key: String get() = entryKey(habitId, date)
}

fun entryKey(habitId: String, date: LocalDate): String = "$habitId|$date"

data class Category(
    val id: String,
    val name: String,
    val emoji: String = "🏷️",
    val order: Int = 0,
    val updatedAt: Long,
)

data class Reminder(
    val id: String,
    val habitId: String,
    val hour: Int,
    val minute: Int,
    val weekdaysMask: Int = ALL_DAYS_MASK,
    val updatedAt: Long,
)

/** Per-device preferences. Never merged from another phone. */
data class Settings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val hideCompleted: Boolean = false,
    /** Icons in the habit's colour (true) or the phone's own emoji colours (false). */
    val tintedIcons: Boolean = true,
    val sound: Boolean = true,
    /** Dog and cat habits woof and meow, on widgets too. Needs [sound]. */
    val animalSounds: Boolean = true,
    val haptics: Boolean = true,
    val animations: Boolean = true,
    val font: AppFont = AppFont.NUNITO,
    /** Daily check-in notification: minutes after midnight. Null = off. */
    val checkInAt: Int? = null,
)

data class AppData(
    val habits: Map<String, Habit> = emptyMap(),
    val entries: Map<String, Entry> = emptyMap(),
    val categories: Map<String, Category> = emptyMap(),
    val reminders: Map<String, Reminder> = emptyMap(),
    /** "habit:<id>" / "category:<id>" / "reminder:<id>" -> deletion time (epoch ms). */
    val tombstones: Map<String, Long> = emptyMap(),
    val settings: Settings = Settings(),
) {
    fun activeHabits(): List<Habit> =
        habits.values.filter { !it.archived }.sortedWith(compareBy({ it.order }, { it.createdAt }))

    fun archivedHabits(): List<Habit> =
        habits.values.filter { it.archived }.sortedByDescending { it.updatedAt }

    fun sortedCategories(): List<Category> =
        categories.values.sortedWith(compareBy({ it.order }, { it.name.lowercase() }))

    fun remindersFor(habitId: String): List<Reminder> =
        reminders.values.filter { it.habitId == habitId }.sortedWith(compareBy({ it.hour }, { it.minute }))

    /** habitId -> (date -> entry), for fast per-day lookups. */
    fun entriesByHabit(): Map<String, Map<LocalDate, Entry>> =
        entries.values.groupBy { it.habitId }.mapValues { (_, list) -> list.associateBy { it.date } }
}
