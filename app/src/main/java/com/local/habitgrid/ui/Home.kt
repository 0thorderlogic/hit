package com.local.habitgrid.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.local.habitgrid.art.Sfx
import com.local.habitgrid.art.Sound
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.logic.Logic
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Titles = listOf("hit", "Today", "Week", "Stats")

@Composable
fun Home(data: AppData, today: LocalDate, tab: Int, rail: Boolean, onTab: (Int) -> Unit) {
    val look = LocalLook.current
    val acts = LocalActs.current
    val byHabit = remember(data.entries) { data.entriesByHabit() }
    val all = remember(data.habits) { data.activeHabits() }
    val categories = remember(data.categories) { data.sortedCategories() }
    var category by remember { mutableStateOf<String?>(null) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    if (category != null && category !in data.categories) category = null
    val matching = remember(all, category, query) {
        all.filter { h -> (category == null || category in h.categoryIds) && (query.isBlank() || h.name.contains(query.trim(), ignoreCase = true)) }
    }
    val hiding = data.settings.hideCompleted
    val unfinished = remember(matching, byHabit, today, hiding) {
        if (!hiding) matching else matching.filter { h -> h.type == HabitType.QUIT || !Logic.isDone(h, byHabit[h.id]?.get(today)?.amount ?: 0.0) }
    }
    val streak = remember(all, byHabit, today) { Logic.overallStreak(all, byHabit, today) }

    val canSearch = all.isNotEmpty()
    LaunchedEffect(acts.searchAsked) { if (acts.searchAsked > 0 && canSearch) searching = true }
    val finder = remember { FocusRequester() }
    LaunchedEffect(searching) { if (searching) runCatching { finder.requestFocus() } }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.displayCutout.union(WindowInsets.navigationBars).only(WindowInsetsSides.Horizontal))) {
        Column(Modifier.fillMaxSize().padding(start = if (rail) 100.dp else 0.dp).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Titles[tab], Modifier.weight(1f), style = T.title, maxLines = 1)
                if (streak > 0) StreakBadge(streak)
                Spacer(Modifier.width(4.dp))
                RoundTap("Open Profile", onClick = { acts.open(Overlay.Profile) }) { G(Glyphs.Sliders, 24.dp, look.muted) }
                Spacer(Modifier.width(4.dp))
                Chunk(look.accent, look.accentEdge, Modifier.size(40.dp), desc = "Add a habit", onClick = { acts.open(Overlay.Edit(null)) }) { G(Glyphs.Plus, 20.dp, look.accentInk) }
            }
            if (categories.isNotEmpty() || all.size >= 7 || searching) {
                if (searching) {
                    HgField(query, { query = it }, "Search habits", Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp).widthIn(max = 480.dp).focusRequester(finder), "Search habits",
                        before = { G(Glyphs.Search, 20.dp, look.muted); Spacer(Modifier.width(10.dp)) },
                        after = { RoundTap("Close search", onClick = { searching = false; query = "" }) { G(Glyphs.Close, 18.dp, look.muted) } })
                } else LazyRow(Modifier.padding(bottom = 6.dp), contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { RoundTap("Search habits", Modifier.height(36.dp), { searching = true }) { G(Glyphs.Search, 20.dp, look.muted) } }
                    if (categories.isNotEmpty()) item { HgChip("All", category == null) { category = null; Sfx.play(Sound.TAP) } }
                    items(categories, key = { it.id }) { c -> HgChip("${c.emoji} ${c.name}", category == c.id) { category = if (category == c.id) null else c.id; Sfx.play(Sound.TAP) } }
                }
            }
            // All four pages stay ready, so switching only moves them. Building one takes long enough
            // to make the pill stutter, so the others are built one by one just after the app opens.
            var ready by remember { mutableIntStateOf(0) }
            LaunchedEffect(Unit) { delay(500); while (ready < 4) { ready++; delay(120) } }
            val last = remember { intArrayOf(tab) }
            val move = remember(tab) { (if (tab >= last[0]) 1 else -1).also { last[0] = tab } }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                for (t in 0..3) if (t == tab || t < ready) key(t) {
                    Page(t, t == tab, move, if (t < 2) unfinished else matching, all, byHabit, data, today, rail, t < 2 && hiding && query.isBlank())
                }
            }
        }
        val go: (Int) -> Unit = { if (it != tab) { onTab(it); Sfx.play(Sound.TAP) } }
        if (rail) RailNav(tab, go, Modifier.align(Alignment.CenterStart).statusBarsPadding().navigationBarsPadding().padding(start = 16.dp))
        else PillNav(tab, go, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp))
    }
}

/** One of the four views. It slides and fades as it comes and goes, and isn't placed at all while hidden. */
@Composable
private fun Page(
    t: Int, shown: Boolean, move: Int, habits: List<Habit>, all: List<Habit>, byHabit: Map<String, Map<LocalDate, Entry>>,
    data: AppData, today: LocalDate, rail: Boolean, hiding: Boolean,
) {
    val seen = remember { Animatable(if (shown) 1f else 0f) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (shown) {
            launch { grow.animateTo(1f, tween(560, easing = FastOutSlowInEasing)) }
            seen.animateTo(1f, tween(240, easing = FastOutSlowInEasing))
        } else {
            seen.animateTo(0f, tween(90))
            grow.snapTo(0f)
        }
    }
    val visible by remember { derivedStateOf { seen.value > 0f } }
    Box(
        Modifier.fillMaxSize().zIndex(if (shown) 1f else 0f).layout { m, c ->
            val p = m.measure(c)
            layout(p.width, p.height) {
                if (shown || visible) p.placeWithLayer(0, 0) {
                    alpha = seen.value
                    translationX = (1 - seen.value) * p.width * (if (shown) move / 9f else -move / 12f)
                }
            }
        },
    ) {
        if (habits.isEmpty()) return@Box Empty(all.isEmpty(), hiding && all.isNotEmpty())
        val pad = PaddingValues(start = 16.dp, end = 16.dp, bottom = (if (rail) 24.dp else 100.dp) + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val cols = (maxWidth / 372.dp).toInt().coerceIn(1, habits.size)
            LazyVerticalGrid(GridCells.Fixed(cols), Modifier.fillMaxSize(), contentPadding = pad, horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                when (t) {
                    0 -> gridView(habits, byHabit, data, today, cols)
                    1 -> todayView(habits, all, byHabit, data, today) { grow.value }
                    2 -> weekView(habits, byHabit, data, today, cols)
                    else -> statsView(habits, byHabit, today) { grow.value }
                }
            }
        }
    }
}

@Composable
private fun StreakBadge(streak: Int) {
    val pop = remember { Animatable(1f) }
    var last by remember { mutableStateOf(streak) }
    LaunchedEffect(streak) { if (last != streak) { last = streak; pop.animateTo(1f, keyframes { durationMillis = 420; 0.8f at 0; 1.16f at 190 }) } }
    Row(
        Modifier.graphicsLayer { scaleX = pop.value; scaleY = pop.value }.semantics(mergeDescendants = true) { contentDescription = "$streak day streak" }.padding(end = 4.dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) { Flame(22.dp); Text("$streak", style = type(18, 22)) }
}

@Composable
private fun Empty(none: Boolean, allDone: Boolean) {
    val look = LocalLook.current
    val acts = LocalActs.current
    Column(Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 100.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        if (none) IconTile("🌱", "green", 88.dp) else if (allDone) Flame(88.dp)
        Spacer(Modifier.height(20.dp))
        Text(if (none) "Start your first habit" else if (allDone) "All done today" else "No habits match", style = T.title, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(
            if (none) "Pick something small you'd like to do often." else if (allDone) "Finished habits are hidden. You can change that in Profile." else "Try another word or category.",
            color = look.muted, textAlign = TextAlign.Center,
        )
        if (none) { Spacer(Modifier.height(24.dp)); MainButton("Add a habit", Modifier.widthIn(max = 260.dp)) { acts.open(Overlay.Edit(null)) } }
    }
}

/** Icon, name and subtitle; tapping the name opens the habit, tapping the icon changes it. */
@Composable
fun RowScope.HabitHead(h: Habit, sub: String?) {
    val acts = LocalActs.current
    IconTile(h.emoji, h.color, 44.dp, desc = "Change icon for ${h.name}", onClick = {
        acts.open(Overlay.Icon(h.emoji, h.color) { Repo.setIcon(h.id, it) })
    })
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    val density = LocalDensity.current
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).pointerInput(h.id) {
            // Right-click menu, for mouse and trackpad.
            awaitPointerEventScope {
                while (true) {
                    val e = awaitPointerEvent()
                    if (e.type == PointerEventType.Press && e.buttons.isSecondaryPressed) {
                        e.changes.forEach { it.consume() }
                        menuAt = with(density) { DpOffset(e.changes[0].position.x.toDp(), (e.changes[0].position.y - size.height).toDp()) }
                    }
                }
            }
        }.clickable(role = Role.Button, onClickLabel = "Open ${h.name}") { acts.open(Overlay.HabitSheet(h.id)) }.padding(start = 12.dp, end = 8.dp),
    ) {
        Text(h.name, style = T.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (!sub.isNullOrEmpty()) Text(sub, style = T.small, color = LocalLook.current.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        DropdownMenu(menuAt != null, { menuAt = null }, offset = menuAt ?: DpOffset.Zero) {
            val pick: (() -> Unit) -> Unit = { menuAt = null; it() }
            DropdownMenuItem({ Text("Open") }, { pick { acts.open(Overlay.HabitSheet(h.id)) } })
            DropdownMenuItem({ Text("Edit") }, { pick { acts.open(Overlay.Edit(h.id)) } })
            DropdownMenuItem({ Text("Archive") }, { pick { Repo.setArchived(h.id, true); acts.say("Archived") } })
        }
    }
}

@Composable
fun subtitle(h: Habit, amount: Double): String {
    val c = LocalContext.current
    return if (Logic.isLocked(h, amount, LocalNow.current)) "Opens at ${clock(c, h.opensAt ?: 0)}" else h.description.ifBlank { Logic.goalSummary(h) }
}

/** A number that hops when it changes. */
@Composable
fun HopNumber(value: Int, color: Color, modifier: Modifier = Modifier, suffix: String = "") {
    val y = remember { Animatable(0f) }
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) { if (value != last) { val up = value > last; last = value; y.animateTo(0f, keyframes { durationMillis = 340; (if (up) -7f else 5f) at 130 }) } }
    Text("$value$suffix", modifier.offset { IntOffset(0, (y.value * density).roundToInt()) }, style = T.number, color = color, maxLines = 1)
}

@Composable
private fun HabitRow(h: Habit, days: Map<LocalDate, Entry>, data: AppData, today: LocalDate) {
    val look = LocalLook.current
    val stats = remember(h, days, today, data.settings.weekStart) { Logic.computeStats(h, days, today, data.settings.weekStart) }
    val amount = days[today]?.amount ?: 0.0
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        HabitHead(h, subtitle(h, amount))
        HopNumber(stats.current, Color(tone(h.color, look.dark).number), Modifier.semantics { contentDescription = "Streak ${stats.current} ${Logic.unitFor(stats.current, stats.unit)}" })
        Spacer(Modifier.width(12.dp))
        TodayButton(h, amount, today)
    }
}

@Composable
fun TodayButton(h: Habit, amount: Double, today: LocalDate) {
    val acts = LocalActs.current
    DayButton(
        h, amount, Modifier.size(44.dp), "Check in ${h.name}", quietTick = true, locked = Logic.isLocked(h, amount, LocalNow.current),
        shake = acts.shakeOf(h.id), temper = (acts.temper[h.id] ?: 0) / FED_UP.toFloat(), onTap = { acts.tap(h.id, today) }, onLongPress = { acts.longPress(h.id, today) },
    )
}

private fun LazyGridScope.gridView(habits: List<Habit>, by: Map<String, Map<LocalDate, Entry>>, data: AppData, today: LocalDate, cols: Int) {
    itemsIndexed(habits, key = { _, h -> h.id }) { i, h ->
        val days = by[h.id] ?: emptyMap()
        Column(Modifier.animateItem()) {
            if (i >= cols) Rule()
            Column(Modifier.padding(top = 13.dp, bottom = 14.dp)) {
                HabitRow(h, days, data, today)
                Spacer(Modifier.height(10.dp))
                MonthGrid(h, days, today)
            }
        }
    }
}

private fun LazyGridScope.todayView(habits: List<Habit>, all: List<Habit>, by: Map<String, Map<LocalDate, Entry>>, data: AppData, today: LocalDate, grow: () -> Float) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        val (done, total) = remember(all, by, today) { Logic.todayProgress(all, by, today) }
        Column(Modifier.padding(top = 8.dp, bottom = 12.dp)) {
            Row(Modifier.padding(bottom = 8.dp)) {
                Text(if (total == 0) "Nothing due today" else "Done today", Modifier.weight(1f))
                if (total > 0) Text("$done of $total", style = T.bold, color = LocalLook.current.accent)
            }
            ThickBar(if (total == 0) 1f else done / total.toFloat(), LocalLook.current.accent, grow = grow)
        }
    }
    items(habits, key = { it.id }) { h ->
        Column(Modifier.animateItem()) { Rule(); Box(Modifier.padding(vertical = 18.dp)) { HabitRow(h, by[h.id] ?: emptyMap(), data, today) } }
    }
}

private fun LazyGridScope.weekView(habits: List<Habit>, by: Map<String, Map<LocalDate, Entry>>, data: AppData, today: LocalDate, cols: Int) {
    val first = Logic.weekStartOf(today, data.settings.weekStart)
    val week = (0L..6L).map { first.plusDays(it) }
    items(cols) { // one header above each column
        val look = LocalLook.current
        Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), Arrangement.spacedBy(8.dp)) {
            week.forEach { d ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val c = when { d == today -> look.text; d.isAfter(today) -> look.muted.copy(alpha = 0.55f); else -> look.muted }
                    Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), style = T.small, color = c)
                    Text("${d.dayOfMonth}", style = type(13, 18, if (d == today) 800 else 600), color = c)
                }
            }
        }
    }
    items(habits, key = { it.id }) { h ->
        val look = LocalLook.current
        val acts = LocalActs.current
        val days = by[h.id] ?: emptyMap()
        val start = Logic.trackingStart(h, days)
        val stats = remember(h, days, today, data.settings.weekStart) { Logic.computeStats(h, days, today, data.settings.weekStart) }
        Column(Modifier.animateItem()) {
            Rule()
            Row(Modifier.padding(top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                HabitHead(h, null)
                HopNumber(stats.current, Color(tone(h.color, look.dark).number))
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 19.dp), Arrangement.spacedBy(8.dp)) {
                week.forEach { d ->
                    if (d.isAfter(today)) Box(Modifier.weight(1f).height(40.dp).graphicsLayer { alpha = 0.4f }.padding(bottom = 2.dp).semantics { contentDescription = "${longDate(d)}, not yet" }) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRoundRect(look.control, cornerRadius = CornerRadius(12.dp.toPx()))
                        }
                    } else {
                        val amount = days[d]?.amount ?: 0.0
                        DayButton(
                            h, amount, Modifier.weight(1f).height(40.dp), "${h.name}, ${longDate(d)}", quietTick = false, tracked = !d.isBefore(start),
                            locked = d == today && Logic.isLocked(h, amount, LocalNow.current), shake = if (d == today) acts.shakeOf(h.id) else 0, temper = if (d == today) (acts.temper[h.id] ?: 0) / FED_UP.toFloat() else 0f,
                            onTap = { acts.tap(h.id, d) }, onLongPress = { acts.longPress(h.id, d) },
                        )
                    }
                }
            }
        }
    }
}

private fun LazyGridScope.statsView(habits: List<Habit>, by: Map<String, Map<LocalDate, Entry>>, today: LocalDate, grow: () -> Float) {
    item(span = { GridItemSpan(maxLineSpan) }) { Text("Last 30 days", Modifier.padding(top = 8.dp, bottom = 6.dp), color = LocalLook.current.muted) }
    items(habits, key = { it.id }) { h ->
        val t = tone(h.color, LocalLook.current.dark)
        val days = by[h.id] ?: emptyMap()
        val (done, expected) = remember(h, days, today) { Logic.last30(h, days, today) }
        val share = if (expected == 0) 0f else min(1f, done / expected.toFloat())
        val word = if (h.type == HabitType.QUIT) "clean days" else "days"
        Column(Modifier.animateItem()) {
            Rule()
            Row(Modifier.padding(top = 18.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                HabitHead(h, if (expected == 0) "Starts counting today" else "$done of $expected $word")
                HopNumber((share * 100).roundToInt(), Color(t.number), suffix = "%")
            }
            ThickBar(share, Color(t.base), Modifier.padding(bottom = 20.dp), grow)
        }
    }
}

/** For count habits elsewhere: "3 of 8 glasses". */
fun amountText(h: Habit, amount: Double): String =
    if (h.kind == TrackKind.YES_NO) "" else "${Logic.fmt(amount)} of ${Logic.fmt(h.target)}${Logic.unitSuffix(h)}"
