package com.local.habitgrid.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.local.habitgrid.Keys
import com.local.habitgrid.PendingImport
import com.local.habitgrid.PendingOpen
import com.local.habitgrid.data.AppData
import com.local.habitgrid.data.Repo
import com.local.habitgrid.data.entryKey
import com.local.habitgrid.logic.Logic
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private val Glide = CubicBezierEasing(0.2f, 0.85f, 0.25f, 1f)

@Composable
fun HabitGridApp() {
    val data by Repo.state.collectAsStateWithLifecycle()
    var today by remember { mutableStateOf(LocalDate.now()) }
    var now by remember { mutableStateOf(LocalTime.now()) }
    var resumed by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { resumed++; onPauseOrDispose { } }
    LaunchedEffect(resumed) {
        while (true) {
            now = LocalTime.now(); today = LocalDate.now()
            delay(60_000L - System.currentTimeMillis() % 60_000L + 50)
        }
    }
    val acts = remember { Acts() }
    DisposableEffect(acts) { Keys.handler = acts::key; onDispose { Keys.handler = null } }
    val view = LocalView.current
    SideEffect { acts.view = view }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var party by remember { mutableStateOf(false) }

    // A widget tap: show the habit, and carry on with the day that was tapped.
    LaunchedEffect(Unit) {
        PendingOpen.target.filterNotNull().collect { t ->
            PendingOpen.target.value = null
            acts.layers.clear()
            party = false
            if (t.habitId !in Repo.state.value.habits) return@collect
            acts.open(Overlay.HabitSheet(t.habitId))
            if (t.date != null) {
                if (Repo.state.value.settings.animations) delay(320)
                acts.tap(t.habitId, t.date)
            }
        }
    }
    LaunchedEffect(acts.partyDue) {
        if (acts.partyDue == 0) return@LaunchedEffect
        if (data.settings.animations) delay(520) // let the tick finish first
        val p = Repo.state.value.let { Logic.todayProgress(it.activeHabits(), it.entriesByHabit(), LocalDate.now()) }
        if (p.second > 0 && p.first == p.second) party = true
    }

    HabitGridTheme(data.settings) {
        CompositionLocalProvider(LocalActs provides acts, LocalNow provides now) {
            val look = LocalLook.current
            val sheetUp = acts.layers.any { it.state.targetState && !it.overlay.page && it.overlay !is Overlay.Ask }
            val pageUp = acts.layers.any { it.state.targetState && it.overlay.page }
            SystemBars(darkBehindClock = look.dark || sheetUp)
            val shrink by animateFloatAsState(if (sheetUp) 1f else 0f, tween(340, easing = Glide), label = "shrink")
            val aside by animateFloatAsState(if (pageUp) 1f else 0f, tween(340, easing = Glide), label = "aside")
            BackHandler(enabled = acts.top() != null) { acts.close() }

            Box(Modifier.fillMaxSize().background(if (sheetUp || shrink > 0f) Color.Black else look.bg)) {
                Box(
                    Modifier.fillMaxSize().graphicsLayer {
                        val s = 1f - 0.06f * shrink
                        scaleX = s; scaleY = s
                        translationX = -size.width * 0.25f * aside
                        if (shrink > 0f) { clip = true; shape = RoundedCornerShape((28 * shrink).dp) }
                    }.background(look.bg),
                ) { Panes(data, today, tab, acts) { tab = it } }

                acts.layers.toList().forEach { layer -> key(layer) { LayerView(layer, data, today, acts) } }

                AnimatedVisibility(party, enter = fadeIn(tween(250)) + scaleIn(tween(300), 1.06f), exit = fadeOut(tween(250))) {
                    BackHandler { party = false }
                    Party(data, today) { party = false }
                }
                ToastView(acts, Modifier.align(Alignment.BottomCenter))
            }
            acts.editing?.let { (id, date) ->
                val h = data.habits[id]
                if (h == null) acts.editing = null
                else DayEditorDialog(h, date, data.entries[entryKey(id, date)], { amount, note -> acts.editing = null; acts.record(id, date, amount, note) }, { acts.editing = null })
            }
            ImportPrompt()
        }
    }
}

/** Home alone, or home beside the picked habit when there's room (tablets, unfolded phones, desktop windows). */
@Composable
private fun Panes(data: AppData, today: LocalDate, tab: Int, acts: Acts, onTab: (Int) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val look = LocalLook.current
    val rail = maxWidth >= 600.dp
    val two = maxWidth >= 840.dp
    val paneWidth = if (maxWidth >= 1200.dp) 440.dp else 380.dp
    LaunchedEffect(two) {
        // Unfolding moves an open habit into the pane; folding brings the pane's habit back as a sheet.
        val sheet = acts.layers.firstOrNull { it.overlay is Overlay.HabitSheet }
        if (two && sheet != null) { acts.picked = (sheet.overlay as Overlay.HabitSheet).id; acts.layers.remove(sheet) }
        val wasPaned = acts.paned
        acts.paned = two
        if (!two && wasPaned) acts.picked?.let { if (it in data.habits) acts.layers.add(0, Layer(Overlay.HabitSheet(it))) }
    }
    LaunchedEffect(acts.tabAsked) { acts.tabAsked?.let { onTab(it); acts.tabAsked = null } }
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) { Home(data, today, tab, rail, onTab) }
        if (two) {
            val h = acts.picked?.let { data.habits[it] }?.takeIf { !it.archived } ?: data.activeHabits().firstOrNull()
            if (h != null) Box(
                Modifier.width(paneWidth).fillMaxHeight().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.End))
                    .padding(top = 12.dp, end = 12.dp, bottom = 12.dp).clip(RoundedCornerShape(24.dp)).background(look.sheet)
                    .border(1.dp, look.line, RoundedCornerShape(24.dp)),
            ) { key(h.id) { HabitSheet(data, h, today) } }
        }
    }
}

@Composable
private fun LayerView(layer: Layer, data: AppData, today: LocalDate, acts: Acts) {
    val look = LocalLook.current
    val o = layer.overlay
    AnimatedVisibility(layer.state, enter = EnterTransition.None, exit = ExitTransition.None) {
        val quick = tween<IntOffset>(340, easing = Glide)
        Box(Modifier.fillMaxSize()) {
            if (o.page) {
                Box(Modifier.fillMaxSize().animateEnterExit(slideInHorizontally(quick) { it }, slideOutHorizontally(quick) { it }).background(look.bg)) {
                    when (o) {
                        Overlay.Profile -> ProfilePage(data)
                        Overlay.Archive -> ArchivePage(data)
                        else -> LicensesPage()
                    }
                }
            } else {
                Box(
                    Modifier.fillMaxSize().animateEnterExit(fadeIn(tween(280)), fadeOut(tween(280))).background(Color.Black.copy(alpha = 0.55f))
                        .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close") { acts.close() },
                )
                if (o is Overlay.Ask) {
                    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 88.dp, start = 16.dp, end = 16.dp), Alignment.TopCenter) {
                        Box(Modifier.animateEnterExit(slideInVertically(quick) { it / 6 } + fadeIn(tween(200)), fadeOut(tween(200)))) { AskCard(o, data) }
                    }
                } else {
                    Box(Modifier.fillMaxSize().statusBarsPadding().padding(top = 12.dp).animateEnterExit(slideInVertically(quick) { it + 200 }, slideOutVertically(quick) { it + 200 }), Alignment.TopCenter) {
                        SheetFrame(acts) {
                            when (o) {
                                is Overlay.HabitSheet -> data.habits[o.id]?.let { HabitSheet(data, it, today) } ?: LaunchedEffect(Unit) { acts.close(quiet = true, force = true) }
                                is Overlay.Edit -> EditSheet(data, o.id, layer)
                                is Overlay.Icon -> IconSheet(o)
                                else -> {}
                            }
                        }
                    }
                }
            }
        }
    }
    LaunchedEffect(layer.state.isIdle, layer.state.currentState) {
        if (layer.state.isIdle && !layer.state.targetState) acts.layers.remove(layer)
    }
}

/** A sheet you can pull down by its handle. */
@Composable
private fun SheetFrame(acts: Acts, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val y = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val limit = with(LocalDensity.current) { 110.dp.toPx() }
    val drag = rememberDraggableState { d -> scope.launch { y.snapTo((y.value + d).coerceAtLeast(0f)) } }
    Box(
        Modifier.widthIn(max = 560.dp).fillMaxSize().offset { IntOffset(0, y.value.roundToInt()) }
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).background(look.sheet)
            .clickable(remember { MutableInteractionSource() }, null, enabled = false) {},
    ) {
        content()
        Box(
            Modifier.fillMaxWidth().height(24.dp).draggable(drag, Orientation.Vertical, onDragStopped = { v ->
                if (y.value > limit || v > 1800f) { acts.close(); if (acts.top() != null) y.animateTo(0f, tween(260, easing = Glide)) } else y.animateTo(0f, tween(260, easing = Glide))
            }),
            Alignment.TopCenter,
        ) { Box(Modifier.padding(top = 8.dp).size(40.dp, 4.dp).background(if (look.dark) Color(0xFF3A4551) else Color(0xFFC3CDD8), RoundedCornerShape(2.dp))) }
    }
}

@Composable
private fun ToastView(acts: Acts, modifier: Modifier) {
    val look = LocalLook.current
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(acts.toastId) { if (acts.toastId > 0) { shown = true; delay(1700); shown = false } }
    AnimatedVisibility(shown, modifier.navigationBarsPadding().padding(bottom = 92.dp), enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut()) {
        Box(Modifier.background(look.text, RoundedCornerShape(20.dp)).padding(horizontal = 18.dp, vertical = 10.dp)) {
            Text(acts.toast ?: "", style = T.bold, color = look.bg)
        }
    }
}

/** Shown when a sync file arrives from another app, or after picking one in Profile. */
@Composable
fun ImportPrompt() {
    val acts = LocalActs.current
    val pending by PendingImport.text.collectAsStateWithLifecycle()
    val text = pending ?: return
    val parsed: Result<AppData> = remember(text) { runCatching { Repo.preview(text) } }
    val dismiss = { PendingImport.text.value = null }
    val incoming = parsed.getOrNull()
    if (incoming == null) {
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Can't import this file") },
            text = { Text(parsed.exceptionOrNull()?.message ?: "The file couldn't be read.") },
            confirmButton = { TextButton(onClick = dismiss) { Text("OK") } },
        )
        return
    }
    val checkIns = incoming.entries.values.count { it.amount > 0 }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Import habits?") },
        text = {
            Text(
                "This file has ${incoming.habits.size} habits and $checkIns check-ins.\n\n" +
                    "Merge keeps the newest version of every habit and day from both phones. Use it for syncing.\n\n" +
                    "Replace throws away what's on this phone and uses the file instead.\n\n" +
                    "Either way, a backup of your current data is saved first.",
            )
        },
        confirmButton = { TextButton(onClick = { Repo.import(incoming, merge = true); acts.say("Merged"); dismiss() }) { Text("Merge") } },
        dismissButton = { TextButton(onClick = { Repo.import(incoming, merge = false); acts.say("Replaced"); dismiss() }) { Text("Replace") } },
    )
}
