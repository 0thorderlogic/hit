package com.local.habitgrid.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.util.LruCache
import androidx.core.content.res.ResourcesCompat
import com.local.habitgrid.R
import com.local.habitgrid.data.AppFont
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/** A habit icon is either one letter or digit (drawn in the app font) or an emoji. */
fun isLetterIcon(icon: String): Boolean =
    icon.codePointCount(0, icon.length) == 1 && Character.isLetterOrDigit(icon.codePointAt(0))

/**
 * Draws icons as bitmaps, centred on what is actually visible rather than on font metrics.
 * Tinting maps an emoji's light and dark parts onto two shades of the habit's colour.
 */
object IconArt {
    private const val SRC = 160
    private const val PAD = 48

    private class Glyph(val bitmap: Bitmap, val ink: Rect)

    private val glyphs = LruCache<String, Glyph>(80)
    private val tiles = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private val faces = HashMap<String, Typeface>()

    /** [weight] is 600, 700 or 800 on Nunito's scale; the other fonts use lighter cuts for the same role. */
    fun typeface(c: Context, font: AppFont, weight: Int = 800): Typeface = synchronized(faces) {
        faces.getOrPut("$font$weight") {
            val i = when (weight) { 600 -> 0; 700 -> 1; else -> 2 }
            val res = when (font) {
                AppFont.NUNITO -> intArrayOf(R.font.nunito_600, R.font.nunito_700, R.font.nunito_800)[i]
                AppFont.INTER -> intArrayOf(R.font.inter_400, R.font.inter_500, R.font.inter_600)[i]
                AppFont.FIRA_SANS -> intArrayOf(R.font.fira_400, R.font.fira_500, R.font.fira_600)[i]
                AppFont.PHONE -> 0
            }
            val fallback = if (i == 0) Typeface.DEFAULT else Typeface.create("sans-serif-medium", if (i == 2) Typeface.BOLD else Typeface.NORMAL)
            if (res == 0) fallback else runCatching { ResourcesCompat.getFont(c.applicationContext, res) }.getOrNull() ?: fallback
        }
    }

    private fun glyph(c: Context, icon: String, font: AppFont): Glyph = synchronized(glyphs) {
        val id = if (isLetterIcon(icon)) icon + font else icon
        glyphs.get(id)?.let { return it }
        val size = SRC + PAD * 2
        val b = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            textSize = SRC.toFloat() * 0.85f
            textAlign = Paint.Align.CENTER
            color = -1
            if (isLetterIcon(icon)) typeface = typeface(c, font)
        }
        Canvas(b).drawText(icon, size / 2f, size / 2f - (p.ascent() + p.descent()) / 2f, p)
        val px = IntArray(size * size)
        b.getPixels(px, 0, size, 0, 0, size, size)
        var l = size; var t = size; var r = -1; var bt = -1
        for (y in 0 until size) for (x in 0 until size) if ((px[y * size + x] ushr 24) > 24) {
            if (x < l) l = x; if (x > r) r = x; if (y < t) t = y; if (y > bt) bt = y
        }
        val ink = if (r < 0) Rect(0, 0, 1, 1) else Rect(l, t, r + 1, bt + 1)
        Glyph(b, ink).also { glyphs.put(id, it) }
    }

    /** The icon on a transparent [px]-sized square. */
    fun tile(c: Context, icon: String, colorKey: String, px: Int, tinted: Boolean, dark: Boolean, font: AppFont): Bitmap {
        val letter = isLetterIcon(icon)
        val key = "$icon|${if (tinted) colorKey else ""}|$px|${letter && !tinted && !dark}|${if (letter) font else ""}"
        tiles.get(key)?.let { return it }
        val g = glyph(c, icon, font)
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val k = if (letter) px * 0.46f / g.ink.height() else px * 0.6f / max(g.ink.width(), g.ink.height())
        val w = g.ink.width() * k
        val h = g.ink.height() * k
        val dst = android.graphics.RectF((px - w) / 2f, (px - h) / 2f, (px + w) / 2f, (px + h) / 2f)
        // Halve big reductions first: a single bilinear step from 160px would look jagged.
        var src = g.bitmap
        var ink = g.ink
        var scale = k
        while (scale < 0.5f) {
            val half = Bitmap.createBitmap(max(1, ink.width() / 2), max(1, ink.height() / 2), Bitmap.Config.ARGB_8888)
            Canvas(half).drawBitmap(src, ink, Rect(0, 0, half.width, half.height), smooth)
            src = half
            ink = Rect(0, 0, half.width, half.height)
            scale *= 2
        }
        Canvas(out).drawBitmap(src, ink, dst, smooth)
        if (tinted) {
            val t = tone(colorKey, true)
            recolor(out) { lum -> mix(t.tintLow, t.tintHigh, lum.pow(0.8f)) }
        } else if (letter && !dark) {
            recolor(out) { LightSkin.text }
        }
        tiles.put(key, out)
        return out
    }

    /** Just the emoji, cropped to its visible edges. */
    fun cropped(c: Context, icon: String, heightPx: Int): Bitmap {
        val key = "crop|$icon|$heightPx"
        tiles.get(key)?.let { return it }
        val g = glyph(c, icon, AppFont.NUNITO)
        val w = max(1, (g.ink.width() * heightPx / g.ink.height().toFloat()).roundToInt())
        val out = Bitmap.createBitmap(w, heightPx, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(g.bitmap, g.ink, Rect(0, 0, w, heightPx), smooth)
        tiles.put(key, out)
        return out
    }

    private val smooth = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private inline fun recolor(b: Bitmap, map: (Float) -> Int) {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        for (i in px.indices) {
            val p = px[i]
            val a = p ushr 24
            if (a == 0) continue
            val lum = (0.299f * ((p shr 16) and 255) + 0.587f * ((p shr 8) and 255) + 0.114f * (p and 255)) / 255f
            px[i] = (a shl 24) or (map(lum) and 0xFFFFFF)
        }
        b.setPixels(px, 0, b.width, 0, 0, b.width, b.height)
    }
}
