package com.local.habitgrid.ui

import android.app.Activity
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.local.habitgrid.R
import com.local.habitgrid.art.DarkSkin
import com.local.habitgrid.art.LightSkin
import com.local.habitgrid.art.Skin
import com.local.habitgrid.art.isDark
import com.local.habitgrid.data.AppFont
import com.local.habitgrid.data.Settings

private fun family(a: Int, b: Int, c: Int) = FontFamily(
    Font(a, FontWeight.W400), Font(a, FontWeight.W600), Font(b, FontWeight.W700), Font(c, FontWeight.W800),
)
private val NunitoF = family(R.font.nunito_600, R.font.nunito_700, R.font.nunito_800)
private val InterF = family(R.font.inter_400, R.font.inter_500, R.font.inter_600)
private val FiraF = family(R.font.fira_400, R.font.fira_500, R.font.fira_600)

fun AppFont.family(): FontFamily = when (this) {
    AppFont.NUNITO -> NunitoF
    AppFont.INTER -> InterF
    AppFont.FIRA_SANS -> FiraF
    AppFont.PHONE -> FontFamily.Default
}

@Immutable
class Look(val skin: Skin, val tinted: Boolean, val font: AppFont) {
    val dark = skin.dark
    val bg = Color(skin.bg)
    val sheet = Color(skin.sheet)
    val line = Color(skin.line)
    val control = Color(skin.control)
    val controlEdge = Color(skin.controlEdge)
    val text = Color(skin.text)
    val muted = Color(skin.muted)
    val accent = Color(skin.accent)
    val accentEdge = Color(skin.accentEdge)
    val accentInk = Color(skin.accentInk)
    val pill = Color(skin.pill)
    val pillOn = Color(skin.pillOn)
    val field = if (dark) bg else Color(0xFFF4F7FA)
    val danger = if (dark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
}

val LocalLook = staticCompositionLocalOf { Look(DarkSkin, true, AppFont.NUNITO) }

@Composable
fun type(size: Int, line: Int, weight: Int = 600, spacing: TextUnit = 0.sp) = style(LocalLook.current.font.family(), size, line, weight, spacing)

private fun style(family: FontFamily, size: Int, line: Int, weight: Int, spacing: TextUnit = 0.sp) = TextStyle(
    fontFamily = family, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = spacing,
)

class Types(f: FontFamily) {
    private val f = f
    private fun type(size: Int, line: Int, weight: Int = 600, spacing: TextUnit = 0.sp) = style(f, size, line, weight, spacing)
    val title = type(26, 32, 800, (-0.2).sp)
    val name = type(17, 22, 800)
    val body = type(15, 20)
    val bold = type(15, 20, 800)
    val small = type(13, 18, 700)
    val number = type(26, 32, 800, (-0.5).sp)
    val stat = type(32, 38, 800, (-0.5).sp)
    val button = type(17, 22, 800)
}

private val AllTypes = AppFont.entries.associateWith { Types(it.family()) }
val T: Types @Composable get() = AllTypes.getValue(LocalLook.current.font)

private fun scheme(s: Skin) = (if (s.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = Color(s.accent), onPrimary = Color(s.accentInk), secondary = Color(s.accent),
    primaryContainer = Color(s.pillOn), onPrimaryContainer = Color(s.text),
    secondaryContainer = Color(s.pillOn), onSecondaryContainer = Color(s.text),
    tertiaryContainer = Color(s.pillOn), onTertiaryContainer = Color(s.text),
    background = Color(s.bg), onBackground = Color(s.text), surface = Color(s.sheet), onSurface = Color(s.text),
    surfaceVariant = Color(s.control), onSurfaceVariant = Color(s.muted), surfaceTint = Color(s.sheet),
    surfaceContainer = Color(s.sheet), surfaceContainerHigh = Color(s.sheet), surfaceContainerHighest = Color(s.control),
    surfaceContainerLow = Color(s.sheet), surfaceContainerLowest = Color(s.bg), outline = Color(s.muted), outlineVariant = Color(s.line),
)

private fun material(family: FontFamily) = Typography().run {
    fun TextStyle.n(w: Int) = copy(fontFamily = family, fontWeight = FontWeight(w), letterSpacing = 0.sp)
    Typography(
        displayLarge = displayLarge.n(800), displayMedium = displayMedium.n(800), displaySmall = displaySmall.n(800),
        headlineLarge = headlineLarge.n(800), headlineMedium = headlineMedium.n(800), headlineSmall = headlineSmall.n(800),
        titleLarge = titleLarge.n(800), titleMedium = titleMedium.n(800), titleSmall = titleSmall.n(800),
        bodyLarge = bodyLarge.n(600), bodyMedium = bodyMedium.n(600), bodySmall = bodySmall.n(600),
        labelLarge = labelLarge.n(800), labelMedium = labelMedium.n(700), labelSmall = labelSmall.n(700),
    )
}

/** Dark or light clock and battery icons, whichever shows up on what's behind them. */
@Composable
fun SystemBars(darkBehindClock: Boolean) {
    val view = LocalView.current
    val dark = LocalLook.current.dark
    LaunchedEffect(dark, darkBehindClock) {
        val window = (view.context as? Activity)?.window ?: return@LaunchedEffect
        WindowCompat.getInsetsController(window, view).run {
            isAppearanceLightStatusBars = !darkBehindClock
            isAppearanceLightNavigationBars = !dark
        }
    }
}

@Composable
fun HabitGridTheme(settings: Settings, content: @Composable () -> Unit) {
    val skin = if (isDark(settings.themeMode, isSystemInDarkTheme())) DarkSkin else LightSkin
    val look = remember(skin, settings.tintedIcons, settings.font) { Look(skin, settings.tintedIcons, settings.font) }
    MaterialTheme(colorScheme = scheme(skin), typography = remember(settings.font) { material(settings.font.family()) }) {
        CompositionLocalProvider(LocalLook provides look, LocalContentColor provides look.text, LocalTextStyle provides AllTypes.getValue(settings.font).body) {
            if (settings.animations) content()
            else CompositionLocalProvider(LocalIndication provides StillIndication, LocalRippleConfiguration provides null, content = content)
        }
    }
}
