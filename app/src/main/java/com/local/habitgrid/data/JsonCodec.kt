package com.local.habitgrid.data

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/**
 * The on-disk format and the sync/export format are the same document:
 *
 * {
 *   "format": "hit-sync", "version": 1, "exportedAt": "2026-12-23T10:00:00Z",
 *   "habits": [...], "categories": [...], "reminders": [...], "entries": [...],
 *   "tombstones": { "habit:<id>": 1766484000000 },
 *   "settings": {...}          // device preferences; ignored when importing
 * }
 *
 * Every record carries "updatedAt" (epoch ms) so two copies can be merged record by record.
 */
object JsonCodec {
    const val FORMAT = "hit-sync"
    /** What files were labelled before the app was renamed. Still read, never written. */
    private const val OLD_FORMAT = "habitgrid-sync"
    const val VERSION = 1

    fun encode(data: AppData): String {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("version", VERSION)
        root.put("exportedAt", Instant.now().toString())
        root.put("habits", JSONArray().apply { data.habits.values.sortedBy { it.order }.forEach { put(habitToJson(it)) } })
        root.put("categories", JSONArray().apply { data.categories.values.forEach { put(categoryToJson(it)) } })
        root.put("reminders", JSONArray().apply { data.reminders.values.forEach { put(reminderToJson(it)) } })
        root.put("entries", JSONArray().apply {
            data.entries.values.sortedWith(compareBy({ it.habitId }, { it.date })).forEach { put(entryToJson(it)) }
        })
        root.put("tombstones", JSONObject().apply { data.tombstones.forEach { (k, v) -> put(k, v) } })
        root.put("settings", settingsToJson(data.settings))
        return root.toString(2)
    }

    /** Throws [IllegalArgumentException] if the text isn't a hit document. */
    fun decode(text: String): AppData {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw IllegalArgumentException("Not a JSON file", e)
        }
        val format = root.optString("format", "")
        if (format !in setOf(FORMAT, OLD_FORMAT) || !root.has("habits")) {
            throw IllegalArgumentException("Not a hit sync file")
        }
        if (root.optInt("version", 1) > VERSION) {
            throw IllegalArgumentException("This file was made by a newer version of hit")
        }
        val habits = root.optJSONArray("habits").objects().map(::habitFromJson).associateBy { it.id }
        val categories = root.optJSONArray("categories").objects().map(::categoryFromJson).associateBy { it.id }
        val reminders = root.optJSONArray("reminders").objects().map(::reminderFromJson).associateBy { it.id }
        val entries = root.optJSONArray("entries").objects().map(::entryFromJson).associateBy { it.key }
        val tombstones = HashMap<String, Long>()
        root.optJSONObject("tombstones")?.let { t -> t.keys().forEach { k -> tombstones[k] = t.optLong(k) } }
        val settings = root.optJSONObject("settings")?.let(::settingsFromJson) ?: Settings()
        return AppData(habits, entries, categories, reminders, tombstones, settings)
    }

    private fun JSONArray?.objects(): List<JSONObject> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optJSONObject(it) }
    }

    private inline fun <reified T : Enum<T>> enumOr(value: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == value } ?: default

    private fun habitToJson(h: Habit) = JSONObject().apply {
        put("id", h.id)
        put("name", h.name)
        put("description", h.description)
        put("emoji", h.emoji)
        put("color", h.color)
        put("archived", h.archived)
        put("order", h.order)
        put("type", h.type.name)
        put("kind", h.kind.name)
        put("unit", h.unit)
        put("target", h.target)
        put("tapMode", h.tapMode.name)
        put("goalType", h.goalType.name)
        put("weekdaysMask", h.weekdaysMask)
        put("quota", h.quota)
        put("intervalDays", h.intervalDays)
        put("streakUnit", h.streakUnit.name)
        put("streakGoal", h.streakGoal)
        put("startDate", h.startDate.toString())
        put("categoryIds", JSONArray(h.categoryIds))
        if (h.opensAt != null) put("opensAt", h.opensAt)
        put("createdAt", h.createdAt)
        put("updatedAt", h.updatedAt)
    }

    private fun habitFromJson(o: JSONObject): Habit {
        val created = o.optLong("createdAt", System.currentTimeMillis())
        val cats = o.optJSONArray("categoryIds")
        return Habit(
            id = o.getString("id"),
            name = o.optString("name", "Habit"),
            description = o.optString("description", ""),
            emoji = o.optString("emoji", "✅"),
            color = o.optString("color", "green"),
            archived = o.optBoolean("archived", false),
            order = o.optInt("order", 0),
            type = enumOr(o.optString("type"), HabitType.BUILD),
            kind = enumOr(o.optString("kind"), TrackKind.YES_NO),
            unit = o.optString("unit", ""),
            target = o.optDouble("target", 1.0).let { if (it.isNaN()) 1.0 else it },
            tapMode = enumOr(o.optString("tapMode"), TapMode.INCREMENT),
            goalType = enumOr(o.optString("goalType"), GoalType.DAILY),
            weekdaysMask = o.optInt("weekdaysMask", ALL_DAYS_MASK),
            quota = o.optInt("quota", 3),
            intervalDays = o.optInt("intervalDays", 2),
            streakUnit = enumOr(o.optString("streakUnit"), StreakUnit.PERIODS),
            streakGoal = o.optInt("streakGoal", 0),
            startDate = parseDate(o.optString("startDate")) ?: LocalDate.now(),
            categoryIds = if (cats == null) emptyList() else (0 until cats.length()).map { cats.getString(it) },
            opensAt = o.optInt("opensAt", -1).takeIf { it in 0 until 24 * 60 },
            createdAt = created,
            updatedAt = o.optLong("updatedAt", created),
        )
    }

    private fun entryToJson(e: Entry) = JSONObject().apply {
        put("habitId", e.habitId)
        put("date", e.date.toString())
        put("amount", e.amount)
        if (e.note.isNotEmpty()) put("note", e.note)
        put("updatedAt", e.updatedAt)
    }

    private fun entryFromJson(o: JSONObject) = Entry(
        habitId = o.getString("habitId"),
        date = parseDate(o.getString("date")) ?: throw IllegalArgumentException("Bad date"),
        amount = o.optDouble("amount", 0.0).let { if (it.isNaN()) 0.0 else it },
        note = o.optString("note", ""),
        updatedAt = o.optLong("updatedAt", 0L),
    )

    private fun categoryToJson(c: Category) = JSONObject().apply {
        put("id", c.id)
        put("name", c.name)
        put("emoji", c.emoji)
        put("order", c.order)
        put("updatedAt", c.updatedAt)
    }

    private fun categoryFromJson(o: JSONObject) = Category(
        id = o.getString("id"),
        name = o.optString("name", "Category"),
        emoji = o.optString("emoji", "🏷️"),
        order = o.optInt("order", 0),
        updatedAt = o.optLong("updatedAt", 0L),
    )

    private fun reminderToJson(r: Reminder) = JSONObject().apply {
        put("id", r.id)
        put("habitId", r.habitId)
        put("hour", r.hour)
        put("minute", r.minute)
        put("weekdaysMask", r.weekdaysMask)
        put("updatedAt", r.updatedAt)
    }

    private fun reminderFromJson(o: JSONObject) = Reminder(
        id = o.getString("id"),
        habitId = o.getString("habitId"),
        hour = o.optInt("hour", 9).coerceIn(0, 23),
        minute = o.optInt("minute", 0).coerceIn(0, 59),
        weekdaysMask = o.optInt("weekdaysMask", ALL_DAYS_MASK),
        updatedAt = o.optLong("updatedAt", 0L),
    )

    private fun settingsToJson(s: Settings) = JSONObject().apply {
        put("themeMode", s.themeMode.name)
        put("weekStart", s.weekStart.name)
        put("hideCompleted", s.hideCompleted)
        put("tintedIcons", s.tintedIcons)
        put("sound", s.sound)
        put("animalSounds", s.animalSounds)
        put("haptics", s.haptics)
        put("animations", s.animations)
        put("font", s.font.name)
        if (s.checkInAt != null) put("checkInAt", s.checkInAt)
    }

    private fun settingsFromJson(o: JSONObject) = Settings(
        themeMode = enumOr(o.optString("themeMode"), ThemeMode.SYSTEM),
        weekStart = enumOr(o.optString("weekStart"), DayOfWeek.MONDAY),
        hideCompleted = o.optBoolean("hideCompleted", false),
        tintedIcons = o.optBoolean("tintedIcons", true),
        sound = o.optBoolean("sound", true),
        animalSounds = o.optBoolean("animalSounds", true),
        haptics = o.optBoolean("haptics", true),
        animations = o.optBoolean("animations", true),
        font = enumOr(o.optString("font"), AppFont.NUNITO),
        checkInAt = o.optInt("checkInAt", -1).takeIf { it in 0 until 24 * 60 },
    )

    private fun parseDate(s: String?): LocalDate? =
        if (s.isNullOrEmpty()) null else runCatching { LocalDate.parse(s) }.getOrNull()
}
