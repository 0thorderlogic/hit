package com.local.habitgrid.ui

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.local.habitgrid.art.IconArt
import com.local.habitgrid.art.cell
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.logic.Logic
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val SlipFace = Color(0xFFEF4444)
val SlipEdge = Color(0xFFB91C1C)

/** The habit's icon on its rounded tile. */
@Composable
fun IconTile(icon: String, colorKey: String, size: Dp, modifier: Modifier = Modifier, desc: String? = null, lazy: Boolean = false, onClick: (() -> Unit)? = null) {
    val look = LocalLook.current
    val context = LocalContext.current
    val px = with(LocalDensity.current) { size.roundToPx() }
    val bitmap: Bitmap? = if (lazy) {
        produceState<Bitmap?>(null, icon, colorKey, px, look) {
            value = withContext(Dispatchers.Default) { IconArt.tile(context, icon, colorKey, px, look.tinted, look.dark, look.font) }
        }.value
    } else remember(icon, colorKey, px, look) { IconArt.tile(context, icon, colorKey, px, look.tinted, look.dark, look.font) }
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.27f))
            .background(if (look.tinted) Color(tone(colorKey, look.dark).badge) else look.control)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics { if (desc != null) contentDescription = desc },
    ) { if (bitmap != null) Image(bitmap.asImageBitmap(), null, Modifier.size(size)) }
}

/** A button with a solid bottom edge that sinks when pressed. */
@Composable
fun Chunk(
    face: Color, edge: Color, modifier: Modifier = Modifier, radius: Dp = 12.dp, desc: String? = null, state: String? = null,
    onLongClick: (() -> Unit)? = null, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val hovered by source.collectIsHoveredAsState()
    val ring = LocalLook.current.text
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(60), label = "press")
    Box(
        modifier
            .drawBehind {
                val d = 4.dp.toPx()
                val r = CornerRadius(radius.toPx())
                drawRoundRect(edge, Offset(0f, d * press), Size(size.width, size.height - d * press), r)
                drawRoundRect(face, Offset(0f, d * press), Size(size.width, size.height - d), r)
                if (hovered && !pressed) drawRoundRect(ring, Offset(0f, 0f), Size(size.width, size.height - d), r, alpha = 0.1f)
                if (focused) {
                    val o = 3.dp.toPx()
                    drawRoundRect(ring, Offset(-o, -o), Size(size.width + o * 2, size.height + o * 2), CornerRadius(radius.toPx() + o), style = Stroke(2.dp.toPx()))
                }
            }
            .combinedClickable(source, null, role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics { if (desc != null) contentDescription = desc; if (state != null) stateDescription = state },
    ) {
        Box(Modifier.matchParentSize().padding(bottom = 4.dp).offset { IntOffset(0, (press * 4.dp.toPx()).roundToInt()) }, Alignment.Center, content = content)
    }
}

@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, quiet: Boolean = false, onClick: () -> Unit) = Box(modifier.fillMaxWidth(), Alignment.Center) {
    val look = LocalLook.current
    Chunk(
        if (quiet) look.control else look.accent, if (quiet) look.controlEdge else look.accentEdge,
        Modifier.widthIn(max = 420.dp).fillMaxWidth().height(52.dp), 14.dp, onClick = onClick,
    ) { Text(text, style = T.button, color = if (quiet) look.text else look.accentInk) }
}

/** Pops, and throws a few small squares, each time [done] turns on. */
@Composable
fun Modifier.celebrate(done: Boolean, color: Color): Modifier {
    val pop = remember { Animatable(1f) }
    val burst = remember { Animatable(1f) }
    var last by remember { mutableStateOf(done) }
    LaunchedEffect(done) {
        if (last == done) return@LaunchedEffect
        last = done
        launch { pop.animateTo(1f, keyframes { durationMillis = 360; 0.8f at 0; (if (done) 1.16f else 0.96f) at 160 }) }
        if (done) { burst.snapTo(0f); burst.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
    }
    return this
        .drawBehind {
            val t = burst.value
            if (t < 1f) for (i in 0 until 10) {
                val a = i / 10f * 6.283f
                val reach = (30 + i % 3 * 12).dp.toPx() * t
                val s = 8.dp.toPx() * (1 - 0.7f * t)
                drawRoundRect(color, Offset(center.x + cos(a) * reach - s / 2, center.y + sin(a) * reach - s / 2), Size(s, s), CornerRadius(s / 4), alpha = 1 - t)
            }
        }
        .graphicsLayer { scaleX = pop.value; scaleY = pop.value }
}

/** A short side-to-side shake each time [key] changes: "not now". */
@Composable
fun Modifier.shake(key: Int): Modifier {
    val x = remember { Animatable(0f) }
    var last by remember { mutableStateOf(key) }
    LaunchedEffect(key) {
        if (last != key) { last = key; x.animateTo(0f, keyframes { durationMillis = 240; -5f at 60; 5f at 150 }) }
    }
    return offset { IntOffset((x.value * density).roundToInt(), 0) }
}

/** One day as a chunky button: a tick, an amount, or a cross for a slip. Used for today and the week view. */
@Composable
fun DayButton(
    habit: Habit, amount: Double, modifier: Modifier, desc: String, quietTick: Boolean, tracked: Boolean = true,
    locked: Boolean = false, shake: Int = 0, temper: Float = 0f, onTap: () -> Unit, onLongPress: () -> Unit,
) {
    val look = LocalLook.current
    val t = tone(habit.color, look.dark)
    val done = tracked && Logic.isDone(habit, amount)
    val slipped = tracked && habit.type == HabitType.QUIT && !done
    val anger by animateFloatAsState(if (locked) temper else 0f, tween(250), label = "anger")
    val partial = !done && !slipped && amount > 0
    Chunk(
        face = when { slipped -> SlipFace; done -> Color(t.base); partial -> Color(t.cell(Logic.fill(habit, amount))); else -> lerp(look.control, SlipFace, anger) },
        edge = when { slipped -> SlipEdge; done || partial -> Color(t.edge); else -> lerp(look.controlEdge, SlipEdge, anger) },
        modifier = modifier.shake(shake).celebrate(done && habit.type == HabitType.BUILD, Color(t.base)),
        desc = desc, state = when { slipped -> "Slipped"; done && habit.type == HabitType.QUIT -> "Clean"; done -> "Done"; locked && temper >= 1f -> "Locked, and fed up with being tapped"; locked -> "Locked"; else -> "Not done" },
        onLongClick = onLongPress, onClick = onTap,
    ) {
        val ink = when { slipped -> Color.White; done -> Color(t.ink); partial -> look.text; else -> Color(t.number) }
        when {
            locked -> G(Glyphs.Clock, 21.dp, lerp(look.muted, Color.White, anger))
            habit.kind != TrackKind.YES_NO && (quietTick || amount > 0) ->
                Text(Logic.fmt(amount) + if (quietTick) "\n" + Logic.fmt(habit.target) else "", style = type(if (quietTick) 12 else 13, 13, 800), color = ink, textAlign = TextAlign.Center, maxLines = 2)
            slipped -> G(Glyphs.Close, 20.dp, ink)
            done || quietTick -> G(Glyphs.Check, 22.dp, ink)
        }
    }
}

/** The last 30 days, read like text: oldest first, today at the end. Fills the full width exactly. */
@Composable
fun MonthGrid(habit: Habit, days: Map<LocalDate, Entry>, today: LocalDate) {
    val t = tone(habit.color, LocalLook.current.dark)
    val start = Logic.trackingStart(habit, days)
    val pop = popOnChange(Logic.fill(habit, days[today]?.amount ?: 0.0))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cols = if (maxWidth < 520.dp) 10 else 15
        val rows = 30 / cols
        val gap = 4.dp
        val cell = (maxWidth - gap * (cols - 1)) / cols
        val tall = minOf(cell, 28.dp)
        Canvas(Modifier.fillMaxWidth().height(tall * rows + gap * (rows - 1)).semantics { contentDescription = "${habit.name}, last 30 days" }) {
            val w = cell.toPx()
            val h = tall.toPx()
            for (i in 0 until 30) {
                val day = today.minusDays(29L - i)
                val k = if (day == today) pop() else 1f
                val fill = if (day.isBefore(start)) 0f else Logic.fill(habit, days[day]?.amount ?: 0.0)
                val x = i % cols * (w + gap.toPx()) + w * (1 - k) / 2
                val y = i / cols * (h + gap.toPx()) + h * (1 - k) / 2
                drawRoundRect(Color(t.cell(fill)), Offset(x, y), Size(w * k, h * k), CornerRadius(h * 0.27f))
            }
        }
    }
}

/** A quick swell each time [value] changes, for the square that stands for today. */
@Composable
private fun popOnChange(value: Float): () -> Float {
    val pop = remember { Animatable(1f) }
    var last by remember { mutableStateOf(value) }
    LaunchedEffect(value) {
        if (last != value) { last = value; pop.animateTo(1f, keyframes { durationMillis = 420; 0.6f at 0; 1.15f at 210 }) }
    }
    return { pop.value }
}

/** One column per week, newest on the right, always filling the full width exactly. */
@Composable
fun HeatGrid(
    habit: Habit, days: Map<LocalDate, Entry>, today: LocalDate, weekStart: DayOfWeek,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val t = tone(habit.color, look.dark)
    val todayFill = Logic.fill(habit, days[today]?.amount ?: 0.0)
    val pop = popOnChange(todayFill)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val d = LocalDensity.current
        val gap = 2.dp
        val cols = ((maxWidth + gap) / 11.dp).toInt().coerceAtLeast(1)
        val cellDp = (maxWidth - gap * (cols - 1)) / cols
        val start = Logic.trackingStart(habit, days)
        val first = Logic.weekStartOf(today, weekStart).minusWeeks((cols - 1).toLong())
        Canvas(Modifier.fillMaxWidth().height(cellDp * 7 + gap * 6).semantics { contentDescription = "${habit.name} history" }) {
            val c = with(d) { cellDp.toPx() }
            val step = c + gap.toPx()
            for (col in 0 until cols) for (row in 0..6) {
                val day = first.plusDays((col * 7 + row).toLong())
                if (day.isAfter(today)) continue
                val s = if (day == today) c * pop() else c
                val f = if (day.isBefore(start)) 0f else Logic.fill(habit, days[day]?.amount ?: 0.0)
                val o = (c - s) / 2
                drawRoundRect(Color(t.cell(f)), Offset(col * step + o, row * step + o), Size(s, s), CornerRadius(s * 0.3f))
            }
        }
    }
}

@Composable
fun ThickBar(progress: Float, color: Color, modifier: Modifier = Modifier, grow: () -> Float = { 1f }) {
    val look = LocalLook.current
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(450, easing = FastOutSlowInEasing), label = "bar")
    Canvas(modifier.fillMaxWidth().height(16.dp)) {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(look.control, cornerRadius = r)
        val w = size.width * p * grow()
        if (w > 1f) {
            clipRect(right = w) { drawRoundRect(color, size = Size(maxOf(w, size.height), size.height), cornerRadius = r) }
            val pad = 8.dp.toPx()
            if (w > pad * 2.5f) drawRoundRect(Color.White, Offset(pad, 4.dp.toPx()), Size(w - pad * 2, 4.dp.toPx()), CornerRadius(2.dp.toPx()), alpha = 0.35f)
        }
    }
}

@Composable
fun HgSwitch(on: Boolean, desc: String, onChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    val x by animateDpAsState(if (on) 28.dp else 4.dp, spring(0.7f, 700f), label = "switch")
    Box(
        Modifier.size(60.dp, 36.dp).clip(RoundedCornerShape(18.dp)).background(if (on) look.accent else look.control)
            .clickable(role = Role.Switch) { onChange(!on) }.semantics { contentDescription = desc; stateDescription = if (on) "On" else "Off" },
    ) {
        Canvas(Modifier.offset(x, 4.dp).size(28.dp)) {
            // A light disc with a darker lower rim, inside the same circle.
            val rim = Path().apply { addOval(Rect(Offset.Zero, size)) }
            drawCircle(Color(0xFFB4C0CC))
            clipPath(rim) { drawCircle(Color(0xFFFAFCFE), center = Offset(center.x, center.y - 3.dp.toPx())) }
        }
    }
}

@Composable
fun RoundTap(desc: String, modifier: Modifier = Modifier, onClick: () -> Unit, content: @Composable BoxScope.() -> Unit) =
    Box(modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = desc, onClick = onClick).semantics { contentDescription = desc }, Alignment.Center, content = content)

@Composable
fun HgChip(label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    Box(
        modifier.height(36.dp).clip(RoundedCornerShape(12.dp)).background(if (on) look.pillOn else look.control)
            .clickable(role = Role.Button, onClick = onClick).semantics { stateDescription = if (on) "Selected" else "Not selected" }.padding(horizontal = 14.dp),
        Alignment.Center,
    ) { Text(label, style = T.small, color = if (on) look.accent else look.text, maxLines = 1) }
}

/** A row of equal choices with one picked. */
@Composable
fun Seg(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val look = LocalLook.current
    Row(Modifier.fillMaxWidth().height(44.dp).clip(RoundedCornerShape(14.dp)).background(look.control).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        options.forEachIndexed { i, o ->
            val on = i == selected
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).background(if (on) (if (look.dark) look.pillOn else Color.White) else Color.Transparent)
                    .clickable(role = Role.RadioButton) { onSelect(i) }.semantics { stateDescription = if (on) "Selected" else "Not selected" },
                Alignment.Center,
            ) { Text(o, style = T.small, color = if (on) look.accent else look.muted, maxLines = 1) }
        }
    }
}

@Composable
fun HgField(
    value: String, onChange: (String) -> Unit, desc: String, modifier: Modifier = Modifier, hint: String = "", error: Boolean = false,
    keyboard: KeyboardOptions = KeyboardOptions.Default, singleLine: Boolean = true,
    before: (@Composable RowScope.() -> Unit)? = null, after: (@Composable RowScope.() -> Unit)? = null, onDone: (() -> Unit)? = null, centered: Boolean = false,
) {
    val look = LocalLook.current
    BasicTextField(
        value, onChange, modifier.semantics { contentDescription = desc }, singleLine = singleLine, minLines = if (singleLine) 1 else 2,
        textStyle = type(16, 22).copy(color = look.text, textAlign = if (centered) TextAlign.Center else TextAlign.Start), cursorBrush = SolidColor(look.accent), keyboardOptions = keyboard,
        keyboardActions = KeyboardActions(onDone = { if (onDone != null) onDone() else defaultKeyboardAction(ImeAction.Done) }),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(look.field)
                    .border(2.dp, if (error) look.danger else look.line, RoundedCornerShape(12.dp))
                    .padding(start = 14.dp, end = if (after != null) 4.dp else 14.dp).height(if (singleLine) 48.dp else 72.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                before?.invoke(this)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = type(16, 22), color = look.muted, maxLines = 1)
                    inner()
                }
                after?.invoke(this)
            }
        },
    )
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(top = 18.dp, bottom = 6.dp), style = T.small, color = LocalLook.current.muted)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) = Text(text, modifier.padding(top = 6.dp), style = type(13, 18), color = LocalLook.current.muted)

@Composable
fun Rule() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalLook.current.line))

private val Tabs = listOf("Grid" to Glyphs.Grid, "Today" to Glyphs.Today, "Week" to Glyphs.Week, "Stats" to Glyphs.Stats)

private val FourFloats = TwoWayConverter<List<Float>, AnimationVector4D>(
    { AnimationVector4D(it[0], it[1], it[2], it[3]) }, { listOf(it.v1, it.v2, it.v3, it.v4) },
)

/**
 * The floating view switcher. The highlight slides to the picked view, which shows its name.
 * One animation holds how open each tab is (0..1). It is only read while measuring and drawing,
 * so nothing recomposes while the pill moves.
 */
@Composable
fun PillNav(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val bold = T.bold
    val measurer = rememberTextMeasurer()
    val labels = remember(measurer, bold) { Tabs.map { (name) -> measurer.measure(name, bold) } }
    val icons = Tabs.map { (_, icon) -> rememberVectorPainter(icon) }
    val open = remember { Animatable(Tabs.indices.map { if (it == selected) 1f else 0f }, FourFloats) }
    LaunchedEffect(selected) { open.animateTo(Tabs.indices.map { if (it == selected) 1f else 0f }, spring(0.8f, 800f)) }

    fun Density.width(i: Int) = lerp(52.dp.toPx(), labels[i].size.width + 66.dp.toPx(), open.value[i])

    Layout(
        content = {
            Tabs.forEachIndexed { i, (name) ->
                Box(
                    Modifier.clip(RoundedCornerShape(24.dp)).clickable(role = Role.Tab) { onSelect(i) }
                        .semantics { contentDescription = name; stateDescription = if (i == selected) "Selected" else "Not selected" }
                        .drawBehind {
                            val f = open.value[i].coerceIn(0f, 1f)
                            val s = 22.dp.toPx()
                            translate(lerp(15.dp.toPx(), 18.dp.toPx(), f), (size.height - s) / 2) {
                                with(icons[i]) { draw(Size(s, s), colorFilter = ColorFilter.tint(lerp(look.muted, look.accent, f))) }
                            }
                            // The name fades in over the second half, once there is room for it.
                            val a = (f * 2 - 1).coerceIn(0f, 1f)
                            if (a > 0f) drawText(labels[i], look.accent, Offset(48.dp.toPx(), (size.height - labels[i].size.height) / 2), a)
                        },
                )
            }
        },
        modifier = modifier.drawBehind {
            for (n in 1..6) drawRoundRect(Color.Black, Offset(-n * 2.dp.toPx(), n * 1.dp.toPx()), Size(size.width + n * 4.dp.toPx(), size.height + n * 2.dp.toPx()), CornerRadius(size.height), alpha = if (look.dark) 0.09f else 0.018f)
            drawRoundRect(look.pill, cornerRadius = CornerRadius(size.height / 2))
            drawRoundRect(if (look.dark) Color(0xFF36424E) else look.line, cornerRadius = CornerRadius(size.height / 2), style = Stroke(1.dp.toPx()))
            var left = 6.dp.toPx()
            var x = 0f
            var w = 0f
            var sum = 0f
            for (i in Tabs.indices) {
                val f = open.value[i]
                x += f * left
                w += f * (labels[i].size.width + 66.dp.toPx())
                sum += f
                left += width(i) + 4.dp.toPx()
            }
            drawRoundRect(look.pillOn, Offset(x / sum, 6.dp.toPx()), Size(w / sum, 48.dp.toPx()), CornerRadius(24.dp.toPx()))
        },
    ) { items, _ ->
        val high = 48.dp.roundToPx()
        val placed = items.mapIndexed { i, m -> m.measure(Constraints.fixed(width(i).roundToInt().coerceAtLeast(0), high)) }
        val gap = 4.dp.roundToPx()
        val edge = 6.dp.roundToPx()
        layout(placed.sumOf { it.width } + gap * (placed.size - 1) + edge * 2, high + edge * 2) {
            var x = edge
            placed.forEach { it.place(x, edge); x += it.width + gap }
        }
    }
}

/** The switcher as a floating rail, for tablets, unfolded phones and landscape. */
@Composable
fun RailNav(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val y = animateDpAsState(6.dp + 60.dp * selected, spring(0.8f, 800f), label = "y")
    Box(modifier.clip(RoundedCornerShape(26.dp)).background(look.pill).border(1.dp, if (look.dark) Color(0xFF36424E) else look.line, RoundedCornerShape(26.dp)).size(76.dp, 248.dp)) {
        Box(Modifier.offset { IntOffset(6.dp.roundToPx(), y.value.roundToPx()) }.size(64.dp, 56.dp).background(look.pillOn, RoundedCornerShape(20.dp)))
        Column(Modifier.padding(6.dp), Arrangement.spacedBy(4.dp)) {
            Tabs.forEachIndexed { i, (name, icon) ->
                val on = i == selected
                Column(
                    Modifier.size(64.dp, 56.dp).clip(RoundedCornerShape(20.dp)).clickable(role = Role.Tab) { onSelect(i) }
                        .semantics(mergeDescendants = true) { stateDescription = if (on) "Selected" else "Not selected" },
                    Arrangement.Center, Alignment.CenterHorizontally,
                ) {
                    G(icon, 22.dp, if (on) look.accent else look.muted)
                    Text(name, style = type(12, 16, 700), color = if (on) look.accent else look.muted)
                }
            }
        }
    }
}
