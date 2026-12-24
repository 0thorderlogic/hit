package com.local.habitgrid.art

import com.local.habitgrid.data.ThemeMode
import kotlin.math.pow
import kotlin.math.roundToInt

private val HueByKey = Hues.associateBy { it.key }
fun hue(key: String): Hue = HueByKey[key] ?: HueByKey.getValue("green")

/** Every colour a habit needs. Shared by the app and the widgets so they always match. */
class Tone(
    /** Tailwind 500 on dark, 600 on light. */
    val base: Int,
    val edge: Int,
    /** Tick and text on top of [base]. */
    val ink: Int,
    /** Big numbers on the page background. */
    val number: Int,
    val empty: Int,
    val badge: Int, val tintLow: Int, val tintHigh: Int,
)

private const val INK_DARK = 0xFF0B0E12.toInt()
private const val INK_LIGHT = 0xFFFFFFFF.toInt()
private val cache = HashMap<String, Tone>()

fun tone(key: String, dark: Boolean): Tone = synchronized(cache) {
    cache.getOrPut("$key$dark") {
        val h = hue(key)
        // The gray families' 900 almost disappears on a near-black page, so they use 800.
        val deep = if (h.gray) h.c800 else h.c900
        val base = if (dark) h.c500 else h.c600
        Tone(
            base = base,
            edge = if (dark) h.c700 else h.c800,
            ink = if (contrast(INK_LIGHT, base) >= 3.0) INK_LIGHT else INK_DARK,
            number = if (dark) h.c200 else h.c700,
            empty = if (dark) mix(0xFF0B0E12.toInt(), deep, 0.58f) else mix(0xFFFFFFFF.toInt(), h.c200, 0.7f),
            badge = deep,
            tintLow = if (h.gray) h.c500 else h.c700,
            tintHigh = h.c200,
        )
    }
}

/** Colour of a day square, from empty (0) to done (1). */
fun Tone.cell(fill: Float): Int = when {
    fill >= 1f -> base
    fill > 0f -> mix(empty, base, 0.3f + 0.4f * fill)
    else -> empty
}

fun mix(a: Int, b: Int, t: Float): Int {
    fun c(s: Int) = (((a shr s) and 255) + (((b shr s) and 255) - ((a shr s) and 255)) * t).roundToInt()
    return (255 shl 24) or (c(16) shl 16) or (c(8) shl 8) or c(0)
}

fun contrast(a: Int, b: Int): Double {
    fun lum(c: Int): Double {
        fun ch(s: Int): Double { val v = ((c shr s) and 255) / 255.0; return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(16) + 0.7152 * ch(8) + 0.0722 * ch(0)
    }
    val x = lum(a); val y = lum(b)
    return (maxOf(x, y) + 0.05) / (minOf(x, y) + 0.05)
}

/** Page colours, shared by Compose and the widgets. */
class Skin(
    val dark: Boolean, val bg: Int, val sheet: Int, val line: Int, val control: Int, val controlEdge: Int,
    val text: Int, val muted: Int, val accent: Int, val accentEdge: Int, val accentInk: Int, val pill: Int, val pillOn: Int,
)

val DarkSkin = Skin(
    true, 0xFF0B0E12.toInt(), 0xFF141920.toInt(), 0xFF29313B.toInt(), 0xFF222A33.toInt(), 0xFF171D24.toInt(),
    0xFFEFF3F7.toInt(), 0xFF9AA6B3.toInt(), 0xFF7CC7FF.toInt(), 0xFF3D8FCB.toInt(), 0xFF06263C.toInt(), 0xFF1E262F.toInt(), 0xFF24475F.toInt(),
)
val LightSkin = Skin(
    false, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFDFE6ED.toInt(), 0xFFE8EDF2.toInt(), 0xFFCBD5DF.toInt(),
    0xFF10161D.toInt(), 0xFF5A6775.toInt(), 0xFF0B7AC4.toInt(), 0xFF075A93.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0xFFD6EBFA.toInt(),
)
/** Pure black background, for widgets on OLED screens. */
val BlackSkin = Skin(
    true, 0xFF000000.toInt(), 0xFF000000.toInt(), DarkSkin.line, DarkSkin.control, DarkSkin.controlEdge,
    DarkSkin.text, DarkSkin.muted, DarkSkin.accent, DarkSkin.accentEdge, DarkSkin.accentInk, DarkSkin.pill, DarkSkin.pillOn,
)

fun isDark(mode: ThemeMode, system: Boolean): Boolean = when (mode) {
    ThemeMode.SYSTEM -> system
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}
