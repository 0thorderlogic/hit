package com.local.habitgrid.data

/**
 * Phone-to-phone sync without a server.
 *
 * Every record has an updatedAt timestamp. Merging two copies keeps, for each record id, whichever
 * copy was changed last. Deleted habits, categories and reminders leave a tombstone (id -> time),
 * so a deletion on one phone wins over an older copy of the same record on the other.
 *
 * Merging is symmetric and repeatable: merge(A, B) and merge(B, A) give the same records, and
 * importing the same file twice changes nothing. To sync two phones both ways: export on A, merge
 * on B, export on B, merge on A.
 */
object Sync {

    fun merge(local: AppData, incoming: AppData): AppData {
        val tombstones = HashMap(local.tombstones)
        incoming.tombstones.forEach { (k, v) -> tombstones[k] = maxOf(tombstones[k] ?: 0L, v) }

        val habits = lww(local.habits, incoming.habits, tombstones, "habit") { it.updatedAt }
        val categories = lww(local.categories, incoming.categories, tombstones, "category") { it.updatedAt }
        val reminders = lww(local.reminders, incoming.reminders, tombstones, "reminder") { it.updatedAt }
            .filterValues { it.habitId in habits }
        val entries = lww(local.entries, incoming.entries, emptyMap(), "entry") { it.updatedAt }
            .filterValues { it.habitId in habits }

        // Drop links to categories that no longer exist.
        val cleanHabits = habits.mapValues { (_, h) ->
            val kept = h.categoryIds.filter { it in categories }
            if (kept.size == h.categoryIds.size) h else h.copy(categoryIds = kept)
        }

        return AppData(
            habits = cleanHabits,
            entries = entries,
            categories = categories,
            reminders = reminders,
            tombstones = tombstones,
            settings = local.settings,
        )
    }

    /** Replace everything except this device's settings. */
    fun replace(local: AppData, incoming: AppData): AppData =
        incoming.copy(settings = local.settings)

    private fun <T> lww(
        a: Map<String, T>,
        b: Map<String, T>,
        tombstones: Map<String, Long>,
        prefix: String,
        updatedAt: (T) -> Long,
    ): Map<String, T> {
        val out = HashMap<String, T>(a.size + b.size)
        for (key in a.keys + b.keys) {
            val x = a[key]
            val y = b[key]
            val pick: T = when {
                x == null -> y
                y == null -> x
                updatedAt(y) > updatedAt(x) -> y
                else -> x
            } ?: continue
            val deletedAt = tombstones["$prefix:$key"]
            if (deletedAt != null && deletedAt >= updatedAt(pick)) continue
            out[key] = pick
        }
        return out
    }
}
