package com.local.habitgrid.ui

import android.appwidget.AppWidgetManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.local.habitgrid.art.IconArt
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.art.Sound
import com.local.habitgrid.art.cell
import com.local.habitgrid.art.isLetterIcon
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.logic.Logic
import com.local.habitgrid.widgets.Widgets
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun HabitSheet(data: AppData, h: Habit, today: LocalDate) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val context = LocalContext.current
    val t = tone(h.color, look.dark)
    val days = remember(data.entries, h.id) { data.entries.values.filter { it.habitId == h.id }.associateBy { it.date } }
    val weekStart = data.settings.weekStart
    val stats = remember(h, days, today, weekStart) { Logic.computeStats(h, days, today, weekStart) }
    val amount = days[today]?.amount ?: 0.0
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var confirm by remember { mutableStateOf<String?>(null) }

    // On short windows the button scrolls with the page instead of covering it.
    val edit: @Composable () -> Unit = { MainButton("Edit habit", quiet = true) { acts.open(Overlay.Edit(h.id)) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val short = maxHeight < 480.dp
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).padding(top = 20.dp).verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(h.emoji, h.color, 44.dp, desc = "Change icon", onClick = { acts.open(Overlay.Icon(h.emoji, h.color) { Repo.setIcon(h.id, it) }) })
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(h.name, style = T.name)
                    Text(subtitle(h, amount), style = T.small, color = look.muted)
                }
                TodayButton(h, amount, today)
            }
            Spacer(Modifier.height(18.dp))
            HeatGrid(h, days, today, weekStart)

            // Streak on the flame, then all days with their share since the start.
            Row(Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 22.dp)) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    FlameNumber(stats.current)
                    Text((if (h.type == HabitType.QUIT) "clean " else "") + Logic.unitFor(1, stats.unit) + " streak", Modifier.padding(top = 8.dp), style = T.small, color = look.muted, textAlign = TextAlign.Center)
                }
                Box(Modifier.width(1.dp).height(64.dp).background(look.line))
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.height(38.dp), Alignment.Center) { Text("${stats.total}", style = T.stat, color = Color(t.number)) }
                    val what = (if (h.type == HabitType.QUIT) "clean " else "") + if (stats.total == 1) "day" else "days"
                    Text("$what, ${(stats.consistency * 100).roundToInt()}% since start", Modifier.padding(top = 8.dp), style = T.small, color = look.muted, textAlign = TextAlign.Center)
                }
            }

            val quota = stats.periodQuota
            if (quota != null) Progress(if (stats.periodLabel == "this month") "This month" else "This week", stats.periodDone ?: 0, quota, Color(t.base), Color(t.number))
            else {
                val first = Logic.weekStartOf(today, weekStart)
                val start = Logic.trackingStart(h, days)
                val done = (0L..6L).map { first.plusDays(it) }.count { !it.isAfter(today) && !it.isBefore(start) && Logic.isDone(h, days[it]?.amount ?: 0.0) }
                val goal = (0L..6L).count { Logic.isPlanned(h, first.plusDays(it)) }.coerceAtLeast(1)
                Progress("This week", done, goal, Color(t.base), Color(t.number))
            }
            if (h.streakGoal > 0) Progress("Streak goal", stats.current, h.streakGoal, Color(t.base), Color(t.number))

            Month(h, days, today, weekStart, month) { month = it }

            Text(
                "Best streak ${stats.longest} ${Logic.unitFor(stats.longest, stats.unit)}" + (stats.startedOn?.let { ". Since ${mediumDate(it)}" } ?: "") + ".",
                Modifier.padding(top = 14.dp), style = T.small, color = look.muted,
            )
            if (h.kind != TrackKind.YES_NO) MonthlyAmounts(h, days, Color(t.base))
            Notes(days) { acts.longPress(h.id, it) }
            val canPin = remember { AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
                if (canPin) HgChip("Add widget", false) { Widgets.requestPin(context, h.id) }
                HgChip("Archive", false) { confirm = "archive" }
                HgChip("Delete", false) { confirm = "delete" }
            }
            if (short) Box(Modifier.padding(bottom = 16.dp)) { edit() }
        }
        if (!short) Box(Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) { edit() }
    }
    }

    if (confirm == "archive") ConfirmDialog("Archive “${h.name}”?", "It leaves your lists but keeps its history. You can restore it from Profile.", "Archive", { acts.close(quiet = true); Repo.setArchived(h.id, true); acts.say("Archived") }) { confirm = null }
    if (confirm == "delete") ConfirmDialog("Delete “${h.name}”?", "It goes for good, with all its history. This can't be undone.", "Delete", { acts.close(quiet = true); Repo.deleteHabit(h.id); acts.say("Deleted") }) { confirm = null }
}

@Composable
private fun FlameNumber(value: Int) {
    val context = LocalContext.current
    val px = with(LocalDensity.current) { 60.dp.roundToPx() }
    val flame = remember(px) { IconArt.cropped(context, "🔥", px) }
    val flicker by rememberInfiniteTransition(label = "flame").animateFloat(0f, 1f, infiniteRepeatable(tween(560), RepeatMode.Reverse), label = "f")
    Box(Modifier.height(38.dp), Alignment.Center) {
        Image(
            flame.asImageBitmap(), null,
            Modifier.layoutTall(60.dp).offset(y = (-8).dp).graphicsLayer { scaleX = 1f + 0.05f * flicker; scaleY = 1f + 0.08f * flicker; transformOrigin = TransformOrigin(0.5f, 1f) },
        )
        // Dark outline first, white number on top.
        Text("$value", style = T.stat.copy(drawStyle = Stroke(with(LocalDensity.current) { 6.dp.toPx() }, join = StrokeJoin.Round)), color = Color(0xFF7C2D12))
        Text("$value", style = T.stat, color = Color.White)
    }
}

/** Draws taller than the row it sits in, without pushing the row apart. */
private fun Modifier.layoutTall(size: Dp) = this.then(
    Modifier.layout { m, _ ->
        val s = size.roundToPx()
        val p = m.measure(Constraints(maxHeight = s, minHeight = s))
        layout(p.width, 0) { p.place(0, -p.height / 2) }
    },
)

@Composable
private fun Progress(label: String, done: Int, goal: Int, color: Color, number: Color) {
    Row(Modifier.padding(bottom = 8.dp)) {
        Text(label, Modifier.weight(1f))
        Text("$done of $goal", style = T.bold, color = number)
    }
    ThickBar(done / goal.toFloat(), color, Modifier.padding(bottom = 18.dp))
}

/** Done days in a row join into one bar. Tap to check off, hold for amount and note. */
@Composable
private fun Month(h: Habit, days: Map<LocalDate, Entry>, today: LocalDate, weekStart: DayOfWeek, month: YearMonth, onMonth: (YearMonth) -> Unit) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val t = tone(h.color, look.dark)
    val start = Logic.trackingStart(h, days)
    Row(Modifier.padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val name = month.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault()).replaceFirstChar { it.titlecase() }
        Text(if (month.year == today.year) name else "$name ${month.year}", Modifier.weight(1f), style = T.name)
        RoundTap("Previous month", onClick = { onMonth(month.minusMonths(1)); Sfx.play(Sound.TAP) }) { G(Glyphs.Left, 22.dp, look.muted) }
        Spacer(Modifier.width(8.dp))
        val more = month.isBefore(YearMonth.from(today))
        RoundTap("Next month", onClick = { if (more) { onMonth(month.plusMonths(1)); Sfx.play(Sound.TAP) } }) { G(Glyphs.Right, 22.dp, if (more) look.muted else look.line) }
    }
    AnimatedContent(month, label = "month", transitionSpec = {
        val dir = if (targetState > initialState) 1 else -1
        (slideInHorizontally(tween(260)) { dir * it / 9 } + fadeIn(tween(200))) togetherWith fadeOut(tween(90))
    }) { m ->
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0L..6L) Text(weekStart.plus(i).getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f), style = T.small, color = look.muted, textAlign = TextAlign.Center)
            }
            val lead = (m.atDay(1).dayOfWeek.value - weekStart.value + 7) % 7
            fun full(d: LocalDate) = !d.isAfter(today) && !d.isBefore(start) && Logic.fill(h, days[d]?.amount ?: 0.0) >= 1f
            for (week in 0..(lead + m.lengthOfMonth() - 1) / 7) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in 0..6) {
                    val n = week * 7 + i - lead + 1
                    if (n !in 1..m.lengthOfMonth()) { Spacer(Modifier.weight(1f).height(36.dp)); continue }
                    val d = m.atDay(n)
                    val e = days[d]
                    val on = full(d)
                    val join = on && i < 6 && n < m.lengthOfMonth() && full(d.plusDays(1))
                    val fill = if (d.isBefore(start)) 0f else Logic.fill(h, e?.amount ?: 0.0)
                    val future = d.isAfter(today)
                    val slip = h.type == HabitType.QUIT && !future && !d.isBefore(start) && !on
                    val face = when { future -> Color.Transparent; slip -> SlipFace; on || fill > 0f -> Color(t.cell(fill)); else -> look.control.copy(alpha = if (Logic.isPlanned(h, d)) 1f else 0.45f) }
                    val ink = when { future -> look.muted.copy(alpha = 0.55f); slip -> Color.White; on -> Color(t.ink); else -> look.text }
                    Box(
                        Modifier.weight(1f).height(36.dp).drawBehind {
                            val r = 12.dp.toPx()
                            drawRoundRect(face, cornerRadius = CornerRadius(r))
                            if (join) drawRect(face, Offset(size.width - r, 0f), Size(r * 2 + 8.dp.toPx(), size.height))
                            if (d == today && !on) drawRoundRect(look.muted, cornerRadius = CornerRadius(r), style = Stroke(1.5.dp.toPx()))
                        }.clip(RoundedCornerShape(12.dp)).combinedClickable(enabled = !future, onLongClick = { acts.longPress(h.id, d) }, onClick = { acts.tap(h.id, d) })
                            .semantics { contentDescription = longDate(d); stateDescription = when { future -> "Not yet"; slip -> "Slipped"; on -> "Done"; fill > 0f -> amountText(h, e?.amount ?: 0.0); else -> "Not done" } },
                        Alignment.Center,
                    ) {
                        Text("$n", style = type(14, 18, 700), color = ink)
                        if (!e?.note.isNullOrEmpty()) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).background(ink, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthlyAmounts(h: Habit, days: Map<LocalDate, Entry>, color: Color) {
    val months = remember(days) {
        days.values.filter { it.amount > 0 }.groupBy { YearMonth.from(it.date) }.mapValues { (_, l) -> l.sumOf { it.amount } }.toSortedMap(compareByDescending { it }).entries.take(12)
    }
    if (months.isEmpty()) return
    val top = months.maxOf { it.value }
    Label("Logged per month")
    months.forEach { (m, v) ->
        Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.format(DateTimeFormatter.ofPattern("MMM yy", Locale.getDefault())), Modifier.width(64.dp), style = T.small)
            ThickBar((v / top).toFloat(), color, Modifier.weight(1f))
            Text(Logic.fmt(v) + Logic.unitSuffix(h), Modifier.padding(start = 10.dp), style = T.small)
        }
    }
}

@Composable
private fun Notes(days: Map<LocalDate, Entry>, onOpen: (LocalDate) -> Unit) {
    val look = LocalLook.current
    val notes = remember(days) { days.values.filter { it.note.isNotBlank() }.sortedByDescending { it.date } }
    Label("Notes")
    if (notes.isEmpty()) Text("Hold a day to add one.", color = look.muted)
    notes.forEach { e ->
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpen(e.date) }.padding(vertical = 8.dp)) {
            Text(mediumDate(e.date), style = T.small, color = look.muted)
            Text(e.note)
        }
    }
}

/** Missed past days only count once you type the phrase, like deleting a GitHub repo. */
@Composable
fun AskCard(o: Overlay.Ask, data: AppData) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val h = data.habits[o.id] ?: return
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var shakes by remember { mutableIntStateOf(0) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val good = Logic.saysPhrase(text)
    val go = {
        if (good) { acts.close(quiet = true); acts.record(o.id, o.date, o.amount, o.note, confirmed = true) }
        else { error = true; shakes++; Sfx.play(Sound.UNCHECK) }
    }
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(look.sheet).border(1.dp, look.line, RoundedCornerShape(24.dp))
            .verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(h.emoji, h.color, 56.dp)
        Text(if (h.type == HabitType.QUIT) "Did you really stay clean?" else "Did you really do it?", Modifier.padding(top = 12.dp, bottom = 4.dp), style = type(20, 26, 800), textAlign = TextAlign.Center)
        Text("${h.name}, ${longDate(o.date)}", color = look.muted, textAlign = TextAlign.Center)
        Text(buildAnnotatedString { append("Type "); withStyle(SpanStyle(fontWeight = FontWeight.W800)) { append("“${Logic.PHRASE}”") }; append(" to check it off") }, Modifier.padding(top = 16.dp, bottom = 8.dp), textAlign = TextAlign.Center)
        HgField(
            text, { text = it; error = false }, "Type ${Logic.PHRASE}", Modifier.shake(shakes).focusRequester(focus), error = error,
            keyboard = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Text, imeAction = ImeAction.Done), onDone = go, centered = true,
        )
        Text(if (error) "Type it exactly, all lowercase" else "", Modifier.padding(vertical = 4.dp), style = T.small, color = look.danger)
        MainButton("Check it off", quiet = !good, onClick = go)
        TextButton(onClick = { acts.close() }) { Text("Cancel", color = look.muted) }
    }
}

/** The all-done moment. */
@Composable
fun Party(data: AppData, today: LocalDate, onClose: () -> Unit) {
    val look = LocalLook.current
    val habits = data.activeHabits()
    val by = remember(data.entries) { data.entriesByHabit() }
    val streak = Logic.overallStreak(habits, by, today)
    val (done, _) = Logic.todayProgress(habits, by, today)
    val t = remember { Animatable(0f) }
    val context = LocalContext.current
    LaunchedEffect(Unit) { Sfx.play(Sound.DONE); Sfx.buzz(context, true); t.animateTo(1f, tween(1300, easing = LinearEasing)) }
    fun part(from: Float, to: Float) = ((t.value - from) / (to - from)).coerceIn(0f, 1f)
    fun pop(x: Float) = if (x < 0.6f) x / 0.6f * 1.14f else 1.14f - (x - 0.6f) / 0.4f * 0.14f

    BoxWithConstraints(Modifier.fillMaxSize().background(look.bg).clickable(remember { MutableInteractionSource() }, null) {}) {
        val short = maxHeight < 620.dp
        val flame: @Composable () -> Unit = {
            Box(
                Modifier.size(if (short) 240.dp else 328.dp, if (short) 200.dp else 240.dp).drawBehind {
                    val k = pop(part(0.1f, 0.65f))
                    listOf(116f to -80f to 14f, 140f to -16f to 10f, 96f to 30f to 18f, 144f to 76f to 12f, 68f to -104f to 10f).forEachIndexed { i, (at, s) ->
                        val c = Color(tone(habits.getOrNull(i % maxOf(1, habits.size))?.color ?: "green", look.dark).base)
                        for (side in listOf(-1, 1)) {
                            val z = s.dp.toPx() * minOf(1f, k)
                            drawRoundRect(c, Offset(center.x + side * at.first.dp.toPx() * k - z / 2, center.y + at.second.dp.toPx() * k - z / 2), Size(z, z), CornerRadius(3.dp.toPx()))
                        }
                    }
                },
                Alignment.Center,
            ) { val k = pop(part(0f, 0.45f)); Flame(if (short) 140.dp else 176.dp, Modifier.graphicsLayer { scaleX = k; scaleY = k }) }
        }
        val words: @Composable () -> Unit = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val shown = maxOf(1, (streak * (1 - (1 - part(0f, 0.5f)).let { it * it * it })).roundToInt())
                Text("$shown", style = type(if (short) 72 else 104, if (short) 80 else 112, 800))
                Text("day streak", style = type(22, 28))
                Text(if (done == 1) "Your habit is done today" else "All $done habits done today", Modifier.padding(top = 8.dp), color = look.muted)
                Row(Modifier.widthIn(max = 340.dp).fillMaxWidth().padding(top = 32.dp), Arrangement.spacedBy(8.dp)) {
                    val first = Logic.weekStartOf(today, data.settings.weekStart)
                    for (i in 0L..6L) {
                        val d = first.plusDays(i)
                        val on = !d.isAfter(today) && habits.any { h -> h.type == HabitType.BUILD && Logic.isDone(h, by[h.id]?.get(d)?.amount ?: 0.0) }
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.padding(bottom = 8.dp), style = T.small, color = look.muted)
                            val k = pop(part(0.32f + i * 0.055f, 0.58f + i * 0.055f))
                            Box(Modifier.fillMaxWidth().height(40.dp).graphicsLayer { scaleX = k; scaleY = k }.drawBehind {
                                val r = CornerRadius(12.dp.toPx()); val e = 4.dp.toPx()
                                drawRoundRect(if (on) Color(0xFFD9741A) else look.controlEdge, cornerRadius = r)
                                drawRoundRect(if (on) Color(0xFFFF9D3D) else look.control, size = Size(size.width, size.height - e), cornerRadius = r)
                            }.padding(bottom = 4.dp), Alignment.Center) { if (on) G(Glyphs.Check, 20.dp, Color(0xFF0B0E12)) }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxSize().padding(16.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.weight(1f).verticalScroll(rememberScrollState()), Alignment.Center) {
                if (short) Row(Modifier.padding(vertical = 16.dp), Arrangement.spacedBy(24.dp), Alignment.CenterVertically) { flame(); words() }
                else Column(horizontalAlignment = Alignment.CenterHorizontally) { flame(); Spacer(Modifier.height(8.dp)); words() }
            }
            MainButton("Continue") { Sfx.play(Sound.CLOSE); onClose() }
        }
    }
}

/** Edit one day: done or slipped, or an amount, plus a note. */
@Composable
fun DayEditorDialog(habit: Habit, date: LocalDate, entry: Entry?, onSave: (Double, String) -> Unit, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf(Logic.fmt(entry?.amount ?: 0.0)) }
    var yes by remember { mutableStateOf((entry?.amount ?: 0.0) > 0) }
    var note by remember { mutableStateOf(entry?.note ?: "") }
    val parsed = Logic.parseAmount(amount)
    val build = habit.type == HabitType.BUILD
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(longDate(date), style = type(20, 26, 800)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(habit.name + if (isLetterIcon(habit.emoji)) "" else " ${habit.emoji}", Modifier.padding(bottom = 12.dp))
                if (habit.kind == TrackKind.YES_NO) Seg(if (build) listOf("Not done", "Done") else listOf("Clean", "Slipped"), if (yes) 1 else 0) { yes = it == 1 }
                else {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        val look = LocalLook.current
                        Chunk(look.control, look.controlEdge, Modifier.size(48.dp), desc = "Less", onClick = { amount = Logic.fmt(((parsed ?: 0.0) - 1).coerceAtLeast(0.0)) }) { G(Glyphs.Minus, 20.dp) }
                        HgField(amount, { amount = it }, "Amount", Modifier.weight(1f), error = parsed == null, keyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal), after = if (habit.unit.isBlank()) null else { { Text(habit.unit, Modifier.padding(end = 10.dp), color = look.muted) } })
                        Chunk(look.control, look.controlEdge, Modifier.size(48.dp), desc = "More", onClick = { amount = Logic.fmt((parsed ?: 0.0) + 1) }) { G(Glyphs.Plus, 20.dp) }
                    }
                    Row(Modifier.padding(top = 10.dp), Arrangement.spacedBy(8.dp)) {
                        if (build) HgChip("Set to goal, ${Logic.fmt(habit.target)}", false) { amount = Logic.fmt(habit.target) }
                        HgChip("Clear", false) { amount = "0" }
                    }
                }
                Label("Note")
                HgField(note, { note = it }, "Note", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(enabled = habit.kind == TrackKind.YES_NO || parsed != null, onClick = {
                onSave(if (habit.kind == TrackKind.YES_NO) (if (yes) 1.0 else 0.0) else (parsed ?: 0.0).coerceAtLeast(0.0), note)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title, style = type(20, 26, 800)) }, text = { Text(message) },
    confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
)
