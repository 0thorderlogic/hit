package com.local.habitgrid.logic

import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.GoalType
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.StreakUnit
import com.local.habitgrid.data.TapMode
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.data.maskHas
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

data class HabitStats(
    val current: Int,
    val longest: Int,
    /** "days", "weeks", "months" or "check-ins". */
    val unit: String,
    /** Done days (build) or clean days (quit), all time. */
    val total: Int,
    /** 0..1 */
    val consistency: Float,
    /** For weekly/monthly goals: progress in the current period. */
    val periodDone: Int? = null,
    val periodQuota: Int? = null,
    val periodLabel: String? = null,
    val startedOn: LocalDate? = null,
)

object Logic {

    /** Daily goal (build) or daily limit (quit). */
    fun goal(h: Habit): Double = when {
        h.kind == TrackKind.YES_NO -> if (h.type == HabitType.BUILD) 1.0 else 0.0
        h.type == HabitType.BUILD -> h.target.coerceAtLeast(0.0001)
        else -> h.target.coerceAtLeast(0.0)
    }

    fun isDone(h: Habit, amount: Double): Boolean = when (h.type) {
        HabitType.BUILD -> amount > 0 && amount >= goal(h)
        HabitType.QUIT -> amount <= goal(h)
    }

    /** How full a day's square is, 0..1. */
    fun fill(h: Habit, amount: Double): Float = when (h.type) {
        HabitType.BUILD -> (amount / goal(h)).toFloat().coerceIn(0f, 1f)
        HabitType.QUIT -> if (amount <= goal(h)) 1f else 0f
    }

    /** First day that counts. Build habits also start at their earliest logged day. */
    fun trackingStart(h: Habit, days: Map<LocalDate, Entry>): LocalDate {
        if (h.type == HabitType.QUIT) return h.startDate
        var start = h.startDate
        for ((d, e) in days) if (e.amount > 0 && d.isBefore(start)) start = d
        return start
    }

    fun effectiveGoalType(h: Habit): GoalType = if (h.type == HabitType.QUIT) GoalType.DAILY else h.goalType

    fun weekStartOf(d: LocalDate, weekStart: DayOfWeek): LocalDate =
        d.minusDays(((d.dayOfWeek.value - weekStart.value + 7) % 7).toLong())

    /** Is this day one the habit asks for? (Specific-days habits have free days.) */
    fun isPlanned(h: Habit, d: LocalDate): Boolean =
        effectiveGoalType(h) != GoalType.SPECIFIC_DAYS || maskHas(h.weekdaysMask, d.dayOfWeek)

    private fun later(a: LocalDate, b: LocalDate) = if (a.isAfter(b)) a else b
    private fun earlier(a: LocalDate, b: LocalDate) = if (a.isBefore(b)) a else b

    fun computeStats(h: Habit, days: Map<LocalDate, Entry>, today: LocalDate, weekStart: DayOfWeek): HabitStats {
        val start = trackingStart(h, days)
        val goalType = effectiveGoalType(h)
        if (start.isAfter(today)) return HabitStats(0, 0, unitLabel(h), 0, 0f, startedOn = start)
        fun done(d: LocalDate) = isDone(h, days[d]?.amount ?: 0.0)

        return when (goalType) {
            GoalType.DAILY -> {
                var run = 0
                var runBeforeToday = 0
                var longest = 0
                var total = 0
                var counted = 0
                val yesterday = today.minusDays(1)
                var d = start
                while (!d.isAfter(today)) {
                    counted++
                    if (done(d)) {
                        run++
                        total++
                    } else {
                        run = 0
                    }
                    if (d == yesterday) runBeforeToday = run
                    longest = max(longest, run)
                    d = d.plusDays(1)
                }
                // An unfinished today doesn't break the streak yet.
                val current = if (done(today)) run else runBeforeToday
                val denom = if (!done(today)) counted - 1 else counted
                HabitStats(current, longest, "days", total, ratio(total, denom), startedOn = start)
            }

            GoalType.SPECIFIC_DAYS -> {
                var run = 0
                var longest = 0
                var total = 0
                var planned = 0
                var plannedDone = 0
                var d = start
                while (!d.isAfter(today)) {
                    val dn = done(d)
                    if (dn) total++
                    if (maskHas(h.weekdaysMask, d.dayOfWeek)) {
                        if (dn) {
                            run++
                            plannedDone++
                            planned++
                        } else if (d != today) {
                            run = 0
                            planned++
                        }
                    }
                    longest = max(longest, run)
                    d = d.plusDays(1)
                }
                HabitStats(run, longest, "days", total, ratio(plannedDone, planned), startedOn = start)
            }

            GoalType.EVERY_N_DAYS -> {
                val n = h.intervalDays.coerceAtLeast(1).toLong()
                var run = 0
                var longest = 0
                var total = 0
                var last: LocalDate? = null
                var d = start
                while (!d.isAfter(today)) {
                    if (done(d)) {
                        val prev = last
                        run = if (prev != null && ChronoUnit.DAYS.between(prev, d) <= n) run + 1 else 1
                        last = d
                        total++
                        longest = max(longest, run)
                    }
                    d = d.plusDays(1)
                }
                val lastDone = last
                val current = if (lastDone != null && ChronoUnit.DAYS.between(lastDone, today) <= n) run else 0
                val span = ChronoUnit.DAYS.between(start, today) + 1
                val expected = ceil(span.toDouble() / n).toInt()
                HabitStats(current, longest, "check-ins", total, ratio(total, expected), startedOn = start)
            }

            GoalType.TIMES_PER_WEEK, GoalType.TIMES_PER_MONTH -> {
                val weekly = goalType == GoalType.TIMES_PER_WEEK
                val quota = h.quota.coerceAtLeast(1)
                fun periodStart(x: LocalDate) = if (weekly) weekStartOf(x, weekStart) else x.withDayOfMonth(1)
                fun nextPeriod(p: LocalDate) = if (weekly) p.plusWeeks(1) else p.plusMonths(1)

                var runPeriods = 0
                var runDays = 0
                var longestPeriods = 0
                var longestDays = 0
                var total = 0
                var metSum = 0.0
                var periods = 0
                var currentCount = 0
                val currentPeriod = periodStart(today)
                var p = periodStart(start)
                while (!p.isAfter(currentPeriod)) {
                    val end = earlier(nextPeriod(p).minusDays(1), today)
                    var count = 0
                    var d = later(p, start)
                    while (!d.isAfter(end)) {
                        if (done(d)) count++
                        d = d.plusDays(1)
                    }
                    total += count
                    val met = count >= quota
                    val isCurrent = p == currentPeriod
                    if (met) {
                        runPeriods++
                        runDays += count
                    } else if (!isCurrent) {
                        runPeriods = 0
                        runDays = 0
                    }
                    longestPeriods = max(longestPeriods, runPeriods)
                    longestDays = max(longestDays, runDays)
                    if (!isCurrent || met) {
                        periods++
                        metSum += min(count, quota).toDouble() / quota
                    }
                    if (isCurrent) currentCount = count
                    p = nextPeriod(p)
                }
                val inPeriods = h.streakUnit == StreakUnit.PERIODS
                HabitStats(
                    current = if (inPeriods) runPeriods else runDays,
                    longest = if (inPeriods) longestPeriods else longestDays,
                    unit = unitLabel(h),
                    total = total,
                    consistency = if (periods == 0) 0f else (metSum / periods).toFloat(),
                    periodDone = currentCount,
                    periodQuota = quota,
                    periodLabel = if (weekly) "this week" else "this month",
                    startedOn = start,
                )
            }
        }
    }

    /** Time locked: today can't be marked done before [Habit.opensAt]. Undoing is always allowed. */
    fun isLocked(h: Habit, todayAmount: Double, now: LocalTime): Boolean =
        h.opensAt != null && h.type == HabitType.BUILD && !isDone(h, todayAmount) && now.hour * 60 + now.minute < h.opensAt

    const val PHRASE = "i really did"
    /** Exact lowercase match. Typing the quotes too is fine. */
    fun saysPhrase(text: String): Boolean = text.trim().let { it == PHRASE || it == "\"$PHRASE\"" }

    /** Turning a missed past day into a good one takes the typed phrase. */
    fun needsPhrase(h: Habit, date: LocalDate, today: LocalDate, old: Double, new: Double): Boolean =
        date.isBefore(today) && !isDone(h, old) && isDone(h, new)

    /** The amount after one tap, or null when the day editor should open instead. */
    fun nextAmount(h: Habit, amount: Double): Double? {
        if (h.kind == TrackKind.YES_NO) return if (amount > 0) 0.0 else 1.0
        if (h.tapMode == TapMode.MANUAL) return null
        val cap = goal(h)
        if (h.type == HabitType.BUILD && amount >= cap) return null
        if (h.type == HabitType.QUIT && cap > 0 && amount >= cap) return null
        return amount + 1.0
    }

    /** Done and expected days over the last 30 days (or since the start, if later). An open today isn't expected yet. */
    fun last30(h: Habit, days: Map<LocalDate, Entry>, today: LocalDate): Pair<Int, Int> {
        val first = later(today.minusDays(29), trackingStart(h, days))
        var span = 0; var done = 0; var planned = 0
        var d = first
        while (!d.isAfter(today)) {
            val ok = isDone(h, days[d]?.amount ?: 0.0)
            if (ok) done++
            if (ok || d != today) { span++; if (isPlanned(h, d)) planned++ }
            d = d.plusDays(1)
        }
        val expected = when (effectiveGoalType(h)) {
            GoalType.DAILY -> span
            GoalType.SPECIFIC_DAYS -> planned
            GoalType.TIMES_PER_WEEK -> ceil(h.quota * span / 7.0).toInt()
            GoalType.TIMES_PER_MONTH -> ceil(h.quota * span / 30.0).toInt()
            GoalType.EVERY_N_DAYS -> ceil(span.toDouble() / h.intervalDays.coerceAtLeast(1)).toInt()
        }
        return done to max(expected, 0)
    }

    /** Does the habit still ask for something on [today]? Weekly and monthly goals never insist on one day. */
    private fun dueOn(h: Habit, days: Map<LocalDate, Entry>, today: LocalDate): Boolean = when (h.goalType) {
        GoalType.DAILY -> true
        GoalType.SPECIFIC_DAYS -> isPlanned(h, today)
        GoalType.EVERY_N_DAYS -> (1 until h.intervalDays.coerceAtLeast(1)).none { isDone(h, days[today.minusDays(it.toLong())]?.amount ?: 0.0) }
        GoalType.TIMES_PER_WEEK, GoalType.TIMES_PER_MONTH -> false
    }

    /**
     * Today's progress over build habits: done to total. Habits that aren't due only count once done,
     * so a rest day never keeps the day from being complete.
     */
    fun todayProgress(habits: List<Habit>, entries: Map<String, Map<LocalDate, Entry>>, today: LocalDate): Pair<Int, Int> {
        var done = 0
        var total = 0
        for (h in habits) {
            if (h.type != HabitType.BUILD || h.archived) continue
            val days = entries[h.id] ?: emptyMap()
            val isDone = isDone(h, days[today]?.amount ?: 0.0)
            if (isDone) done++
            if (isDone || dueOn(h, days, today)) total++
        }
        return done to total
    }

    /** Build habits that are due today and not done yet. */
    fun leftToday(habits: List<Habit>, entries: Map<String, Map<LocalDate, Entry>>, today: LocalDate): List<Habit> = habits.filter { h ->
        val days = entries[h.id] ?: emptyMap()
        h.type == HabitType.BUILD && !h.archived && !isDone(h, days[today]?.amount ?: 0.0) && dueOn(h, days, today)
    }

    /** Days in a row with at least one build habit done. An empty today doesn't break it yet. */
    fun overallStreak(habits: List<Habit>, entries: Map<String, Map<LocalDate, Entry>>, today: LocalDate): Int {
        val active = HashSet<LocalDate>()
        for (h in habits) if (h.type == HabitType.BUILD) entries[h.id]?.forEach { (d, e) -> if (isDone(h, e.amount)) active += d }
        var d = if (today in active) today else today.minusDays(1)
        var n = 0
        while (d in active) { n++; d = d.minusDays(1) }
        return n
    }

    fun unitLabel(h: Habit): String = when (effectiveGoalType(h)) {
        GoalType.TIMES_PER_WEEK -> if (h.streakUnit == StreakUnit.PERIODS) "weeks" else "days"
        GoalType.TIMES_PER_MONTH -> if (h.streakUnit == StreakUnit.PERIODS) "months" else "days"
        GoalType.EVERY_N_DAYS -> "check-ins"
        else -> "days"
    }

    /** Singular/plural unit for a number, e.g. 1 day / 3 days. */
    fun unitFor(count: Int, unit: String): String =
        if (count == 1) unit.removeSuffix("s") else unit

    fun goalSummary(h: Habit): String {
        if (h.type == HabitType.QUIT) {
            return when (h.kind) {
                TrackKind.YES_NO -> "Quit · every slip-free day counts"
                else -> "Quit · stay at or below ${fmt(h.target)}${unitSuffix(h)} a day"
            }
        }
        val perDay = when (h.kind) {
            TrackKind.YES_NO -> ""
            else -> " · ${fmt(h.target)}${unitSuffix(h)} a day"
        }
        val repeat = when (h.goalType) {
            GoalType.DAILY -> "Every day"
            GoalType.SPECIFIC_DAYS -> weekdaysText(h.weekdaysMask)
            GoalType.TIMES_PER_WEEK -> "${h.quota}× a week"
            GoalType.TIMES_PER_MONTH -> "${h.quota}× a month"
            GoalType.EVERY_N_DAYS -> "Every ${h.intervalDays} days"
        }
        return repeat + perDay
    }

    fun unitSuffix(h: Habit): String = when {
        h.kind == TrackKind.MEASURE && h.unit.isNotBlank() -> " ${h.unit}"
        h.kind == TrackKind.COUNT && h.unit.isNotBlank() -> " ${h.unit}"
        else -> ""
    }

    fun weekdaysText(mask: Int): String {
        if (mask == 0b1111111) return "Every day"
        if (mask == 0b0011111) return "Weekdays"
        if (mask == 0b1100000) return "Weekends"
        return DayOfWeek.values().filter { maskHas(mask, it) }
            .joinToString(", ") { it.getDisplayName(java.time.format.TextStyle.SHORT, Locale.getDefault()) }
    }

    fun fmt(d: Double): String =
        if (d % 1.0 == 0.0) d.toLong().toString()
        else String.format(Locale.US, "%.2f", d).trimEnd('0').trimEnd('.')

    fun parseAmount(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

    private fun ratio(a: Int, b: Int): Float = if (b <= 0) (if (a > 0) 1f else 0f) else (a.toFloat() / b).coerceIn(0f, 1f)
}
