package com.local.habitgrid.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

const val CHECK_PATH = "M5 12.25l4.5 4.5L19 7.25"

/** The app's own line icons, 24×24, optically centred. */
object Glyphs {
    private fun line(d: String, w: Float = 2.4f) = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(PathParser().parsePathString(d).toNodes(), stroke = SolidColor(Color.Black), strokeLineWidth = w, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        .build()

    private fun box(x: Int, y: Int) = "M${x + 1} ${y}h4a1 1 0 0 1 1 1v4a1 1 0 0 1-1 1h-4a1 1 0 0 1-1-1v-4a1 1 0 0 1 1-1z"

    val Check = line(CHECK_PATH, 2.6f)
    val Close = line("M6 6l12 12M18 6L6 18")
    val Plus = line("M12 5v14M5 12h14")
    val Minus = line("M5 12h14")
    val Grid = line(box(4, 4) + box(14, 4) + box(4, 14) + box(14, 14))
    val Today = line("M4 6h2M4 12h2M4 18h2M11 6h9M11 12h9M11 18h9")
    val Week = line("M7 4h10a3 3 0 0 1 3 3v10a3 3 0 0 1-3 3H7a3 3 0 0 1-3-3V7a3 3 0 0 1 3-3zM4 9.5h16M9.33 9.5V20M14.67 9.5V20")
    val Stats = line("M5 20v-7M12 20V4M19 20V9")
    val Sliders = line("M4 7h7M17 7h3M4 17h3M13 17h7M17 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0M13 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0")
    val Left = line("M14.5 6l-6 6 6 6")
    val Right = line("M9.5 6l6 6-6 6")
    val Down = line("M6 9.5l6 6 6-6")
    val Up = line("M6 14.5l6-6 6 6")
    val Search = line("M17 10.5a6.5 6.5 0 1 1-13 0a6.5 6.5 0 1 1 13 0M15.5 15.5L20 20")
    val Clock = line("M20 12a8 8 0 1 1-16 0a8 8 0 1 1 16 0M12 7.5V12l3 2")
    val Trash = line("M4.5 7h15M9.5 7V4.5h5V7M6.5 7l1 12.5h9l1-12.5M10.5 11v5M13.5 11v5", 2f)
    val Pencil = line("M4.5 19.5l1-4.5L15.5 5l3.500 3.500L9 18.500z", 2f)
    val Flame: ImageVector = ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .addPath(PathParser().parsePathString("M12 2.5C13.2 6.7 19 8.8 19 14.5a7 7 0 0 1-14 0c0-2.3 1-4.2 2.5-5.6.5 1.5 1.2 2.3 2 2.6C9.2 8.2 10.2 5 12 2.5z").toNodes(), fill = SolidColor(Color(0xFFFF9D3D)))
        .addPath(PathParser().parsePathString("M12 12.5c.7 1.7 3 2.5 3 5a3 3 0 0 1-6 0c0-2.5 2.300-3.300 3-5z").toNodes(), fill = SolidColor(Color(0xFFFFD98A)))
        .build()
}

@Composable
fun G(icon: ImageVector, size: Dp = 22.dp, tint: Color = LocalLook.current.text, desc: String? = null, modifier: Modifier = Modifier) =
    Icon(icon, desc, modifier.size(size), tint)

@Composable
fun Flame(size: Dp, modifier: Modifier = Modifier) = Image(rememberVectorPainter(Glyphs.Flame), null, modifier.size(size))
