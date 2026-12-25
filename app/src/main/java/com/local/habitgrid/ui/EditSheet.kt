package com.local.habitgrid.ui

import android.Manifest
import android.os.Build
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.local.habitgrid.art.EmojiSearch
import com.local.habitgrid.art.Hues
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.art.Sound
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.ALL_DAYS_MASK
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Category
import com.local.habitgrid.data.GoalType
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Reminder
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.StreakUnit
import com.local.habitgrid.data.TapMode
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.data.maskHas
import com.local.habitgrid.data.maskToggle
import com.local.habitgrid.logic.Logic
import com.local.habitgrid.reminders.ReminderScheduler
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun EditSheet(data: AppData, habitId: String?, layer: Layer) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val context = LocalContext.current
    val isNew = habitId == null
    val original = remember {
        habitId?.let { data.habits[it] } ?: Repo.newHabitTemplate().let { h ->
            val used = data.activeHabits().map { it.color }.toSet()
            h.copy(emoji = "🎯", color = listOf("green", "amber", "blue", "fuchsia", "teal", "rose", "violet", "orange", "sky", "red").firstOrNull { it !in used } ?: "green")
        }
    }
    val firstReminders = remember { habitId?.let { data.remindersFor(it) } ?: emptyList() }
    var h by remember { mutableStateOf(original) }
    var reminders by remember { mutableStateOf(firstReminders) }
    var target by remember { mutableStateOf(Logic.fmt(original.target)) }
    var streakGoal by remember { mutableStateOf(if (original.streakGoal > 0) "${original.streakGoal}" else "") }
    var more by remember { mutableStateOf(!isNew && (original.type == HabitType.QUIT || original.kind != TrackKind.YES_NO || original.streakGoal > 0)) }
    var dialog by remember { mutableStateOf<String?>(null) }
    var nameError by remember { mutableStateOf(false) }
    var shakes by remember { mutableIntStateOf(0) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    val value = Logic.parseAmount(target)
    val targetOk = h.kind == TrackKind.YES_NO || (value != null && (if (h.type == HabitType.BUILD) value > 0 else value >= 0))
    val dirty = h != original || reminders != firstReminders || target != Logic.fmt(original.target) || streakGoal != (if (original.streakGoal > 0) "${original.streakGoal}" else "")
    DisposableEffect(dirty) { layer.guard = { if (dirty) dialog = "discard"; !dirty }; onDispose { layer.guard = null } }

    fun save() {
        if (h.name.isBlank()) { nameError = true; shakes++; Sfx.play(Sound.UNCHECK); return }
        if (!targetOk) { more = true; Sfx.play(Sound.UNCHECK); return }
        Repo.saveHabit(
            h.copy(
                name = h.name.trim(), description = h.description.trim(), unit = h.unit.trim(),
                target = if (h.kind == TrackKind.YES_NO) 1.0 else (value ?: 1.0),
                streakGoal = streakGoal.toIntOrNull()?.coerceAtLeast(0) ?: 0,
                goalType = if (h.type == HabitType.QUIT) GoalType.DAILY else h.goalType,
                weekdaysMask = if (h.weekdaysMask == 0) ALL_DAYS_MASK else h.weekdaysMask,
                opensAt = if (h.type == HabitType.QUIT) null else h.opensAt,
            ),
            reminders,
        )
        acts.close(quiet = true, force = true)
        Sfx.play(Sound.CHECK)
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 20.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isNew) "New habit" else "Edit habit", Modifier.weight(1f), style = T.title)
            RoundTap("Close", onClick = { acts.close() }) { G(Glyphs.Close, 22.dp, look.muted) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            val pickIcon = { acts.open(Overlay.Icon(h.emoji, h.color) { h = h.copy(emoji = it) }) }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconTile(h.emoji, h.color, 104.dp, desc = "Change icon", onClick = pickIcon)
                TextButton(onClick = pickIcon) { Text("Change icon", style = T.small, color = Color(tone(h.color, look.dark).number)) }
            }
            Label("Name", Modifier.padding(top = 0.dp))
            HgField(h.name, { if (it.length <= 60) h = h.copy(name = it); nameError = false }, "Name", Modifier.shake(shakes), error = nameError, keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            if (nameError) Text("Enter a name", Modifier.padding(top = 4.dp), style = T.small, color = look.danger)
            Label("Description")
            HgField(h.description, { if (it.length <= 120) h = h.copy(description = it) }, "Description", keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))

            Label("Color")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Hues.chunked(8).forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        line.forEach { hue ->
                            val on = h.color == hue.key
                            Box(
                                Modifier.weight(1f).aspectRatio(1f).then(if (on) Modifier.border(2.dp, look.text, RoundedCornerShape(12.dp)).padding(4.dp) else Modifier)
                                    .clip(RoundedCornerShape(if (on) 8.dp else 10.dp)).background(Color(tone(hue.key, look.dark).base))
                                    .clickable { h = h.copy(color = hue.key); Sfx.play(Sound.TAP) }
                                    .semantics { contentDescription = hue.label; stateDescription = if (on) "Selected" else "Not selected" },
                            )
                        }
                        repeat(8 - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }

            if (h.type == HabitType.BUILD) {
                Label("Goal")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(GoalType.DAILY to "Every day", GoalType.SPECIFIC_DAYS to "Certain days", GoalType.TIMES_PER_WEEK to "Times a week", GoalType.TIMES_PER_MONTH to "Times a month", GoalType.EVERY_N_DAYS to "Every few days")
                        .forEach { (type, label) -> HgChip(label, h.goalType == type) { h = h.copy(goalType = type); Sfx.play(Sound.TAP) } }
                }
                when (h.goalType) {
                    GoalType.DAILY -> {}
                    GoalType.SPECIFIC_DAYS -> { WeekdayPicker(h.weekdaysMask, data.settings.weekStart) { h = h.copy(weekdaysMask = it) }; Hint("Other days are free and never break your streak.") }
                    GoalType.TIMES_PER_WEEK, GoalType.TIMES_PER_MONTH -> {
                        val weekly = h.goalType == GoalType.TIMES_PER_WEEK
                        Stepper(if (weekly) "Days a week" else "Days a month", h.quota, 1..(if (weekly) 7 else 31)) { h = h.copy(quota = it) }
                        Label("Count my streak in")
                        Seg(listOf("Days", if (weekly) "Weeks" else "Months"), if (h.streakUnit == StreakUnit.DAYS) 0 else 1) { h = h.copy(streakUnit = if (it == 0) StreakUnit.DAYS else StreakUnit.PERIODS) }
                    }
                    GoalType.EVERY_N_DAYS -> { Stepper("At least once every", h.intervalDays, 2..30, "days") { h = h.copy(intervalDays = it) }; Hint("Your streak counts check-ins.") }
                }

                Spacer(Modifier.height(18.dp))
                Rule()
                Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Time lock", style = T.name)
                        Text(if (h.opensAt != null) "Opens each day at" else "Check in any time of day", style = T.small, color = look.muted)
                    }
                    h.opensAt?.let { at -> HgChip(clock(context, at), true, Modifier.padding(end = 10.dp)) { dialog = "lock" } }
                    HgSwitch(h.opensAt != null, "Time lock") { on -> h = h.copy(opensAt = if (on) 21 * 60 else null); Sfx.flip(on); Sfx.buzz(context, false) }
                }
                Rule()
            }

            Label("Reminders")
            reminders.forEach { r ->
                Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(look.control).padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(clock(context, r.hour * 60 + r.minute), Modifier.weight(1f), style = T.name)
                        RoundTap("Remove reminder", onClick = { reminders = reminders - r }) { G(Glyphs.Trash, 20.dp, look.muted) }
                    }
                    Box(Modifier.padding(end = 6.dp)) { WeekdayPicker(r.weekdaysMask, data.settings.weekStart, look.bg) { m -> reminders = reminders.map { if (it.id == r.id) it.copy(weekdaysMask = m) else it } } }
                }
            }
            HgChip("Add a reminder", false) {
                if (Build.VERSION.SDK_INT >= 33 && !ReminderScheduler.canNotify(context)) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                dialog = "reminder"
            }

            Row(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(12.dp)).clickable { more = !more; Sfx.play(Sound.TAP) }.padding(vertical = 12.dp), Arrangement.Center, Alignment.CenterVertically) {
                Text("More options", style = T.bold, color = look.muted); Spacer(Modifier.width(6.dp)); G(if (more) Glyphs.Up else Glyphs.Down, 18.dp, look.muted)
            }
            AnimatedVisibility(more) {
                Column {
                    Label("Habit type", Modifier.padding(top = 0.dp))
                    Seg(listOf("Build", "Quit"), h.type.ordinal) { i ->
                        val type = HabitType.entries[i]
                        if (type != h.type) { h = h.copy(type = type); if (type == HabitType.QUIT && h.kind != TrackKind.YES_NO && target == "1") target = "0" }
                    }
                    Hint(if (h.type == HabitType.BUILD) "Mark each day you do it." else "Every day counts as clean until you log a slip.")
                    Label("Track")
                    Seg(listOf("Done or not", "Count", "Amount"), h.kind.ordinal) { h = h.copy(kind = TrackKind.entries[it]) }
                    if (h.kind != TrackKind.YES_NO) {
                        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
                            Column(Modifier.weight(1f)) { Label(if (h.type == HabitType.BUILD) "Daily goal" else "Stay at or below"); HgField(target, { target = it }, "Daily goal", error = !targetOk, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)) }
                            Column(Modifier.weight(1f)) { Label("Unit"); HgField(h.unit, { h = h.copy(unit = it) }, "Unit", hint = "km, pages") }
                        }
                        if (!targetOk) Text("Enter a number", Modifier.padding(top = 4.dp), style = T.small, color = look.danger)
                        Label("When I tap it")
                        Seg(listOf("Add 1", "Ask for the total"), h.tapMode.ordinal) { h = h.copy(tapMode = TapMode.entries[it]) }
                    }
                    Label("Streak goal, optional")
                    HgField(streakGoal, { v -> streakGoal = v.filter(Char::isDigit).take(4) }, "Streak goal", hint = "30", keyboard = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Label(if (h.type == HabitType.QUIT) "Clean since" else "Tracking starts")
                    HgChip(mediumDate(h.startDate), false) { dialog = "date" }
                    Label("Categories")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        data.sortedCategories().forEach { c ->
                            val on = c.id in h.categoryIds
                            HgChip("${c.emoji} ${c.name}", on) { h = h.copy(categoryIds = if (on) h.categoryIds - c.id else h.categoryIds + c.id) }
                        }
                        HgChip("New category", false) { dialog = "category" }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
        Box(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { MainButton(if (isNew) "Add habit" else "Save") { save() } }
    }

    when (dialog) {
        "lock" -> TimeDialog("Opens each day at", h.opensAt ?: (21 * 60), { h = h.copy(opensAt = it) }) { dialog = null }
        "reminder" -> TimeDialog("Remind me at", 9 * 60, { m ->
            val mask = if (h.type == HabitType.BUILD && h.goalType == GoalType.SPECIFIC_DAYS && h.weekdaysMask != 0) h.weekdaysMask else ALL_DAYS_MASK
            reminders = reminders + Reminder(Repo.newId(), h.id, m / 60, m % 60, mask, 0L)
        }) { dialog = null }
        "discard" -> ConfirmDialog("Discard your changes?", "They haven't been saved.", "Discard", { acts.close(force = true) }) { dialog = null }
        "category" -> CategoryDialog(null, { name, emoji -> h = h.copy(categoryIds = h.categoryIds + Repo.saveCategory(Category(Repo.newId(), name, emoji, updatedAt = 0L)).id) }) { dialog = null }
        "date" -> {
            val state = rememberDatePickerState(h.startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
            DatePickerDialog(
                onDismissRequest = { dialog = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { h = h.copy(startDate = minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate(), LocalDate.now())) }
                        dialog = null
                    }) { Text("Set date") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } },
            ) { DatePicker(state) }
        }
    }
}

@Composable
fun TimeDialog(title: String, minutes: Int, onSet: (Int) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(minutes / 60, minutes % 60, DateFormat.is24HourFormat(context))
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title, style = type(20, 26, 800)) },
        text = { Box(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.Center) { TimePicker(state) } },
        confirmButton = { TextButton(onClick = { onSet(state.hour * 60 + state.minute); onDismiss() }) { Text("Set time") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun Stepper(label: String, value: Int, range: IntRange, suffix: String = "", onChange: (Int) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Chunk(look.control, look.controlEdge, Modifier.size(44.dp), desc = "Less", onClick = { onChange((value - 1).coerceIn(range)); Sfx.play(Sound.TAP) }) { G(Glyphs.Minus, 20.dp) }
        Text(if (suffix.isEmpty()) "$value" else "$value $suffix", style = T.name, textAlign = TextAlign.Center)
        Chunk(look.control, look.controlEdge, Modifier.size(44.dp), desc = "More", onClick = { onChange((value + 1).coerceIn(range)); Sfx.play(Sound.TAP) }) { G(Glyphs.Plus, 20.dp) }
    }
}

@Composable
fun WeekdayPicker(mask: Int, weekStart: DayOfWeek, off: Color = LocalLook.current.control, onChange: (Int) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), Arrangement.spacedBy(6.dp)) {
        for (i in 0L..6L) {
            val day = weekStart.plus(i)
            val on = maskHas(mask, day)
            Box(
                Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(12.dp)).background(if (on) look.accent else off).clickable { onChange(maskToggle(mask, day)); Sfx.play(Sound.TAP) }
                    .semantics { contentDescription = day.getDisplayName(TextStyle.FULL, Locale.getDefault()); stateDescription = if (on) "On" else "Off" },
                Alignment.Center,
            ) { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2), style = T.small, color = if (on) look.accentInk else look.text) }
        }
    }
}

@Composable
fun CategoryDialog(initial: Category?, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var emoji by remember { mutableStateOf(initial?.emoji ?: "🏷️") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(if (initial == null) "New category" else "Edit category", style = type(20, 26, 800)) },
        text = {
            Column {
                Label("Name", Modifier.padding(top = 0.dp)); HgField(name, { name = it }, "Category name", hint = "Fitness")
                Label("Emoji"); HgField(emoji, { if (it.length <= 8) emoji = it }, "Category emoji")
            }
        },
        confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), emoji.ifBlank { "🏷️" }); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Search every emoji the phone can draw, or type a single letter to use as the icon. */
@Composable
fun IconSheet(o: Overlay.Icon) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val context = LocalContext.current
    var icon by remember { mutableStateOf(o.icon) }
    var query by remember { mutableStateOf("") }
    val found by produceState(EmojiSearch.Starter, query) { value = if (query.isBlank()) EmojiSearch.Starter else withContext(Dispatchers.Default) { EmojiSearch.find(EmojiSearch.load(context), query) } }
    val grid = rememberLazyGridState()
    LaunchedEffect(found) { grid.scrollToItem(0) }
    Column(Modifier.fillMaxSize().imePadding()) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 20.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Icon", Modifier.weight(1f), style = T.title)
            RoundTap("Close", onClick = { acts.close() }) { G(Glyphs.Close, 22.dp, look.muted) }
        }
        LazyVerticalGrid(
            GridCells.Adaptive(48.dp), Modifier.weight(1f).fillMaxWidth(), grid, PaddingValues(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), Alignment.Center) { IconTile(icon, o.color, 104.dp, Modifier.celebrate(false, Color.Transparent)) } }
            item(span = { GridItemSpan(maxLineSpan) }) {
                HgField(
                    query, { query = it }, "Search emoji, or type one letter", Modifier.padding(bottom = 12.dp), "Search, or type one letter",
                    before = { G(Glyphs.Search, 20.dp, look.muted); Spacer(Modifier.width(10.dp)) },
                    after = { if (query.isNotEmpty()) RoundTap("Clear search", onClick = { query = "" }) { G(Glyphs.Close, 18.dp, look.muted) } else Spacer(Modifier.width(1.dp)) },
                )
            }
            if (found.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("No emoji found", Modifier.padding(top = 16.dp), color = look.muted, textAlign = TextAlign.Center) }
            items(found, key = { it }) { e ->
                val on = e == icon
                BoxWithConstraints(Modifier.aspectRatio(1f).then(if (on) Modifier.border(2.dp, Color(tone(o.color, look.dark).base), RoundedCornerShape(15.dp)) else Modifier), Alignment.Center) {
                    IconTile(e, o.color, if (on) maxWidth - 8.dp else maxWidth, desc = e, lazy = true, onClick = { icon = e; Sfx.play(Sound.TAP, e) })
                }
            }
        }
        Box(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { MainButton("Save") { o.onPick(icon); acts.close(quiet = true); Sfx.play(Sound.CHECK) } }
    }
}
