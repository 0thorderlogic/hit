package com.local.habitgrid.widgets

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.PathParser
import com.local.habitgrid.art.IconArt
import com.local.habitgrid.art.Skin
import com.local.habitgrid.art.cell
import com.local.habitgrid.art.mix
import com.local.habitgrid.art.tone
import com.local.habitgrid.data.Entry
import com.local.habitgrid.data.Habit
import com.local.habitgrid.data.HabitType
import com.local.habitgrid.data.Settings
import com.local.habitgrid.data.TrackKind
import com.local.habitgrid.logic.Logic
import com.local.habitgrid.ui.CHECK_PATH
import com.local.habitgrid.ui.clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Draws a whole widget as one bitmap, [w] by [h] in dp. */
class WidgetArt(private val c: Context, private val w: Int, private val h: Int, private val skin: Skin, private val settings: Settings, private val back: WidgetBack) {
    companion object {
        const val PAD = 16f
        const val HEAD = 18f
        const val ICON_COL = 40f

        fun multiDates(w: Int, today: LocalDate): List<LocalDate> {
            val cols = floor((w - PAD * 2 - ICON_COL) / 27f).toInt().coerceIn(3, 14)
            return (cols - 1 downTo 0).map { today.minusDays(it.toLong()) }
        }
    }

    // Stay well under the size launchers accept, since portrait and landscape travel together.
    private val d = min(c.resources.displayMetrics.density, sqrt(700_000f / (w * h)))
    private val bmp = Bitmap.createBitmap(max(1, (w * d).toInt()), max(1, (h * d).toInt()), Bitmap.Config.ARGB_8888)
    private val canvas = Canvas(bmp).apply { scale(d, d) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val img = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val box = RectF()
    // Small text needs more contrast when the wallpaper shows through.
    private val muted = if (back == WidgetBack.SOLID) skin.muted else mix(skin.muted, skin.text, 0.65f)

    private fun round(x: Float, y: Float, bw: Float, bh: Float, r: Float, color: Int) {
        fill.color = color
        box.set(x, y, x + bw, y + bh)
        canvas.drawRoundRect(box, r, r, fill)
    }

    private fun background() {
        if (back.alpha > 0) round(0f, 0f, w.toFloat(), h.toFloat(), 24f, (skin.bg and 0xFFFFFF) or (back.alpha shl 24))
    }

    private fun words(s: String, x: Float, cy: Float, size: Float, weight: Int, color: Int, align: Paint.Align = Paint.Align.LEFT, maxW: Float = Float.MAX_VALUE) {
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
        p.typeface = IconArt.typeface(c, settings.font, weight)
        p.textSize = size
        p.color = color
        p.textAlign = align
        val t = if (maxW < Float.MAX_VALUE) TextUtils.ellipsize(s, p, maxW, TextUtils.TruncateAt.END).toString() else s
        canvas.drawText(t, x, cy + size * 0.35f, p) // capitals centred on cy
    }

    private fun icon(habit: Habit, x: Float, y: Float, size: Float) {
        val t = tone(habit.color, skin.dark)
        round(x, y, size, size, size * 0.27f, if (settings.tintedIcons) t.badge else skin.control)
        val b = IconArt.tile(c, habit.emoji, habit.color, max(1, (size * d).toInt()), settings.tintedIcons, skin.dark, settings.font)
        box.set(x, y, x + size, y + size)
        canvas.drawBitmap(b, null, box, img)
    }

    private fun stroke(path: String, cx: Float, cy: Float, size: Float, color: Int, width: Float = 2.5f) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND; this.color = color }
        canvas.save()
        canvas.translate(cx - size / 2, cy - size / 2)
        canvas.scale(size / 24f, size / 24f)
        canvas.drawPath(PathParser.createPathFromPathData(path), p)
        canvas.restore()
    }

    /** The same chunky button as in the app. */
    private fun button(habit: Habit, amount: Double, x: Float, y: Float, s: Float) {
        val t = tone(habit.color, skin.dark)
        val done = Logic.isDone(habit, amount)
        val slip = habit.type == HabitType.QUIT && !done
        val part = !done && !slip && amount > 0
        val face = when { slip -> 0xFFEF4444.toInt(); done -> t.base; part -> t.cell(Logic.fill(habit, amount)); else -> skin.control }
        val edge = when { slip -> 0xFFB91C1C.toInt(); done || part -> t.edge; else -> skin.controlEdge }
        round(x, y, s, s, 12f, edge)
        round(x, y, s, s - 4, 12f, face)
        val cx = x + s / 2
        val cy = y + (s - 4) / 2
        val ink = when { slip -> -1; done -> t.ink; part -> skin.text; else -> t.number }
        when {
            Logic.isLocked(habit, amount, LocalTime.now()) -> stroke("M20 12a8 8 0 1 1-16 0a8 8 0 1 1 16 0M12 7.5V12l3 2", cx, cy, 21f, skin.muted)
            habit.kind != TrackKind.YES_NO -> { words(Logic.fmt(amount), cx, cy - 6.5f, 12f, 800, ink, Paint.Align.CENTER); words(Logic.fmt(habit.target), cx, cy + 6.5f, 12f, 800, ink, Paint.Align.CENTER) }
            slip -> stroke("M6 6l12 12M18 6L6 18", cx, cy, 20f, ink)
            else -> stroke(CHECK_PATH, cx, cy, 22f, ink)
        }
    }

    fun card(habit: Habit, days: Map<LocalDate, Entry>, today: LocalDate, small: Boolean): Bitmap {
        background()
        val t = tone(habit.color, skin.dark)
        val amount = days[today]?.amount ?: 0.0
        val s = 44f
        val pad = if (small) 14f else PAD
        icon(habit, pad, pad, s)
        button(habit, amount, w - pad - s, pad, s)
        var y = pad + s
        val narrow = small || w < 230
        if (!narrow) {
            val stats = Logic.computeStats(habit, days, today, settings.weekStart)
            val number = "${stats.current}"
            val np = TextPaint().apply { typeface = IconArt.typeface(c, settings.font); textSize = 26f }
            val nx = w - pad - s - 12
            words(number, nx, pad + s / 2, 26f, 800, t.number, Paint.Align.RIGHT)
            val room = nx - np.measureText(number) - 10 - (pad + s + 12)
            val sub = if (Logic.isLocked(habit, amount, LocalTime.now())) "Opens at ${clock(c, habit.opensAt ?: 0)}" else habit.description.ifBlank { Logic.goalSummary(habit) }
            words(habit.name, pad + s + 12, pad + 13f, 17f, 800, skin.text, maxW = room)
            words(sub, pad + s + 12, pad + 33f, 13f, 700, muted, maxW = room)
        } else if (h >= 128) {
            words(habit.name, pad, y + 18, 15f, 800, skin.text, maxW = w - pad * 2)
            y += 26
        }
        grid(habit, days, today, pad, y + 10, w - pad * 2, h - y - 10 - pad)
        return bmp
    }

    /** Fills the space exactly from edge to edge, newest week on the right. */
    private fun grid(habit: Habit, days: Map<LocalDate, Entry>, today: LocalDate, x: Float, y: Float, gw: Float, gh: Float) {
        val gap = 2.5f
        val cell = min(22f, (gh - gap * 6) / 7)
        if (cell < 4.5f) return
        val cols = max(1, floor((gw + gap) / (cell + gap)).toInt())
        val gx = if (cols > 1) (gw - cols * cell) / (cols - 1) else 0f
        val t = tone(habit.color, skin.dark)
        val start = Logic.trackingStart(habit, days)
        val first = Logic.weekStartOf(today, settings.weekStart).minusWeeks((cols - 1).toLong())
        val top = y + (gh - cell * 7 - gap * 6) / 2
        for (col in 0 until cols) for (row in 0..6) {
            val day = first.plusDays((col * 7 + row).toLong())
            if (day.isAfter(today)) continue
            val f = if (day.isBefore(start)) 0f else Logic.fill(habit, days[day]?.amount ?: 0.0)
            round(x + col * (cell + gx), top + row * (cell + gap), cell, cell, cell * 0.3f, t.cell(f))
        }
    }

    fun multi(habits: List<Habit>, by: Map<String, Map<LocalDate, Entry>>, dates: List<LocalDate>, today: LocalDate): Bitmap {
        background()
        val left = PAD + ICON_COL
        val colW = (w - PAD - left) / dates.size
        val rowH = (h - PAD * 2 - HEAD) / habits.size
        dates.forEachIndexed { i, day ->
            words(day.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), left + colW * (i + 0.5f), PAD + 6, 12f, if (day == today) 800 else 700, if (day == today) skin.text else muted, Paint.Align.CENTER)
        }
        habits.forEachIndexed { r, habit ->
            val t = tone(habit.color, skin.dark)
            val days = by[habit.id] ?: emptyMap()
            val start = Logic.trackingStart(habit, days)
            val cy = PAD + HEAD + rowH * (r + 0.5f)
            val ic = min(30f, rowH - 4)
            icon(habit, PAD, cy - ic / 2, ic)
            val tile = min(colW - 4, rowH - 4)
            dates.forEachIndexed { i, day ->
                val f = if (day.isBefore(start)) 0f else Logic.fill(habit, days[day]?.amount ?: 0.0)
                val cx = left + colW * (i + 0.5f)
                round(cx - tile / 2, cy - tile / 2, tile, tile, min(7f, tile * 0.28f), t.cell(f))
                if (day == today && f < 1f && Logic.isLocked(habit, days[day]?.amount ?: 0.0, LocalTime.now()))
                    stroke("M20 12a8 8 0 1 1-16 0a8 8 0 1 1 16 0M12 7.5V12l3 2", cx, cy, tile * 0.72f, skin.muted, 2.2f)
            }
        }
        return bmp
    }
}
