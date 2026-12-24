package com.local.habitgrid.data

import android.content.Context
import com.local.habitgrid.reminders.ReminderScheduler
import com.local.habitgrid.widgets.Widgets
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Single source of truth. The whole state lives in memory as an immutable [AppData] and is written
 * to one JSON file (same format as export) after every change, on a background thread.
 */
object Repo {
    private const val FILE_NAME = "habitgrid.json"
    private const val MAX_BACKUPS = 5

    private lateinit var appContext: Context
    private lateinit var file: File
    private val io = Executors.newSingleThreadExecutor()
    private val _state = MutableStateFlow(AppData())
    val state: StateFlow<AppData> get() = _state

    @Volatile
    private var initialized = false

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        appContext = context.applicationContext
        file = File(appContext.filesDir, FILE_NAME)
        val tmp = File(appContext.filesDir, "$FILE_NAME.tmp")
        if (!file.exists() && tmp.exists()) tmp.renameTo(file)
        _state.value = if (file.exists()) {
            try {
                JsonCodec.decode(file.readText())
            } catch (e: Exception) {
                // Never silently overwrite data we couldn't read: keep the broken file aside.
                file.copyTo(File(appContext.filesDir, "habitgrid.unreadable-${System.currentTimeMillis()}.json"), overwrite = true)
                AppData()
            }
        } else {
            AppData()
        }
        initialized = true
    }

    fun newId(): String = UUID.randomUUID().toString()

    private fun now(): Long = System.currentTimeMillis()

    private fun update(block: (AppData) -> AppData) {
        val next: AppData
        synchronized(this) {
            val current = _state.value
            next = block(current)
            if (next === current) return
            _state.value = next
            val snapshot = JsonCodec.encode(next)
            io.execute { writeAtomically(file, snapshot) }
            io.execute { runCatching { Widgets.refreshAll(appContext) } }
        }
        ReminderScheduler.rescheduleAll(appContext, next)
    }

    /** Runs [block] on the writer thread once every change made so far is on disk and drawn. */
    fun afterPendingWrites(block: () -> Unit) = io.execute(block)

    /** Waits until the bytes are really on storage, so a dead battery can't leave an empty file behind. */
    private fun writeSynced(target: File, text: String) = FileOutputStream(target).use {
        it.write(text.toByteArray())
        it.fd.sync()
    }

    private fun writeAtomically(target: File, text: String) {
        val tmp = File(target.parentFile, target.name + ".tmp")
        writeSynced(tmp, text)
        if (!tmp.renameTo(target)) {
            target.delete()
            tmp.renameTo(target)
        }
    }

    // ---- Habits -------------------------------------------------------------------------------

    fun newHabitTemplate(): Habit {
        val t = now()
        return Habit(id = newId(), name = "", startDate = LocalDate.now(), createdAt = t, updatedAt = t)
    }

    /** Saves the habit and replaces its reminders with [reminders]. */
    fun saveHabit(habit: Habit, reminders: List<Reminder>) = update { d ->
        val t = now()
        val isNew = habit.id !in d.habits
        val order = if (isNew) (d.habits.values.maxOfOrNull { it.order } ?: -1) + 1 else habit.order
        val saved = habit.copy(order = order, updatedAt = t)

        val oldReminders = d.reminders.values.filter { it.habitId == habit.id }
        val newIds = reminders.map { it.id }.toSet()
        val remMap = d.reminders.toMutableMap()
        val tomb = d.tombstones.toMutableMap()
        oldReminders.filter { it.id !in newIds }.forEach {
            remMap.remove(it.id)
            tomb["reminder:${it.id}"] = t
        }
        reminders.forEach { r ->
            val old = remMap[r.id]
            if (old == null || old.hour != r.hour || old.minute != r.minute || old.weekdaysMask != r.weekdaysMask) {
                remMap[r.id] = r.copy(habitId = habit.id, updatedAt = t)
            }
        }
        d.copy(habits = d.habits + (saved.id to saved), reminders = remMap, tombstones = tomb)
    }

    private fun edit(habitId: String, change: (Habit) -> Habit) = update { d ->
        val h = d.habits[habitId] ?: return@update d
        val next = change(h)
        if (next == h) d else d.copy(habits = d.habits + (habitId to next.copy(updatedAt = now())))
    }

    fun setIcon(habitId: String, icon: String) = edit(habitId) { it.copy(emoji = icon) }

    fun setArchived(habitId: String, archived: Boolean) = edit(habitId) { it.copy(archived = archived) }

    fun deleteHabit(habitId: String) = update { d ->
        val t = now()
        val tomb = d.tombstones.toMutableMap()
        tomb["habit:$habitId"] = t
        val rems = d.reminders.filterValues { it.habitId == habitId }
        rems.keys.forEach { tomb["reminder:$it"] = t }
        d.copy(
            habits = d.habits - habitId,
            entries = d.entries.filterValues { it.habitId != habitId },
            reminders = d.reminders - rems.keys,
            tombstones = tomb,
        )
    }

    /** Moves a habit up (-1) or down (+1) among the active habits. */
    fun moveHabit(habitId: String, delta: Int) = update { d ->
        val list = d.activeHabits().toMutableList()
        val i = list.indexOfFirst { it.id == habitId }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@update d
        val tmp = list[i]
        list[i] = list[j]
        list[j] = tmp
        val t = now()
        val habits = d.habits.toMutableMap()
        list.forEachIndexed { index, h ->
            if (h.order != index) habits[h.id] = h.copy(order = index, updatedAt = t)
        }
        d.copy(habits = habits)
    }

    // ---- Entries ------------------------------------------------------------------------------

    fun setEntry(habitId: String, date: LocalDate, amount: Double, note: String) = update { d ->
        val key = entryKey(habitId, date)
        val old = d.entries[key]
        val cleanAmount = amount.coerceAtLeast(0.0)
        val cleanNote = note.trim()
        if (old != null && old.amount == cleanAmount && old.note == cleanNote) return@update d
        if (old == null && cleanAmount == 0.0 && cleanNote.isEmpty()) return@update d
        // Cleared days stay as amount-0 records so the clearing also syncs to other phones.
        d.copy(entries = d.entries + (key to Entry(habitId, date, cleanAmount, cleanNote, now())))
    }

    // ---- Categories ---------------------------------------------------------------------------

    fun saveCategory(category: Category): Category {
        var saved = category
        update { d ->
            val order = if (category.id in d.categories) category.order
            else (d.categories.values.maxOfOrNull { it.order } ?: -1) + 1
            saved = category.copy(order = order, updatedAt = now())
            d.copy(categories = d.categories + (saved.id to saved))
        }
        return saved
    }

    fun deleteCategory(categoryId: String) = update { d ->
        val t = now()
        val habits = d.habits.mapValues { (_, h) ->
            if (categoryId in h.categoryIds) h.copy(categoryIds = h.categoryIds - categoryId, updatedAt = t) else h
        }
        d.copy(
            categories = d.categories - categoryId,
            habits = habits,
            tombstones = d.tombstones + ("category:$categoryId" to t),
        )
    }

    // ---- Settings -----------------------------------------------------------------------------

    fun updateSettings(block: (Settings) -> Settings) = update { d -> d.copy(settings = block(d.settings)) }

    // ---- Import / export ----------------------------------------------------------------------

    fun exportJson(): String = JsonCodec.encode(state.value)

    /** Parses without applying, so the UI can show what's in the file first. */
    fun preview(text: String): AppData = JsonCodec.decode(text)

    fun import(incoming: AppData, merge: Boolean) {
        backup("before-import")
        update { d -> if (merge) Sync.merge(d, incoming) else Sync.replace(d, incoming) }
    }

    /** Keeps the last [MAX_BACKUPS] copies inside the app's private storage. */
    fun backup(reason: String) {
        val dir = File(appContext.filesDir, "backups").apply { mkdirs() }
        val text = JsonCodec.encode(state.value)
        writeSynced(File(dir, "hit-$reason-${System.currentTimeMillis()}.json"), text)
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(MAX_BACKUPS)?.forEach { it.delete() }
    }
}
