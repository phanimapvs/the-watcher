package dev.akshobhya.screenlog.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.akshobhya.screenlog.R
import kotlin.math.abs
import kotlin.math.pow

enum class ThemeName(val accent: Color) {
    Teal(Color(0xFF3DDCBF)), Ember(Color(0xFFFF7A5C)), Gold(Color(0xFFF5BF4F)), Lime(Color(0xFFA8E05F)),
    Ocean(Color(0xFF5CB8FF)), Violet(Color(0xFFB79BFF)), Rose(Color(0xFFFF85B3)), Silver(Color(0xFFDFE5EA)),
}

@Immutable
data class Palette(
    val accent: Color,
    val ink: Color, // text on the accent
    val bg: Color,
    val dim: Color, // secondary text
    val line: Color,
    val surf: Color,
    val glowA: Color,
    val glowB: Color,
    val soft: Color, // selected pill
    val edge: Color,
    val deep: Color,
    val mid: Color,
    val text: Color, // slightly tinted white
    val track: Color, // empty part of rings and bars
)

val TEAL = Palette(
    ThemeName.Teal.accent, Color(0xFF03211B), Color(0xFF040706), Color(0xFFA9B8B4), Color(0xFF263532), Color(0xFF0D1413),
    Color(0xFF0B3F35), Color(0xFF07302F), Color(0xFF0F332C), Color(0xFF2D5A50), Color(0xFF145044), Color(0xFF23907C), Color(0xFFDBE6E3), Color(0xFF2C3B37),
)

/** hue 0..360, saturation and lightness 0..1 */
private fun hsl(c: Color): Triple<Float, Float, Float> {
    val hi = maxOf(c.red, c.green, c.blue); val lo = minOf(c.red, c.green, c.blue); val l = (hi + lo) / 2; val d = hi - lo
    if (d == 0f) return Triple(0f, 0f, l)
    val h = when (hi) { c.red -> (c.green - c.blue) / d + 6; c.green -> (c.blue - c.red) / d + 2; else -> (c.red - c.green) / d + 4 }
    return Triple(h * 60 % 360, d / (1 - abs(2 * l - 1)), l)
}

/** Moves a teal shade to another accent's hue, so one accent colour defines a whole theme. */
private fun tint(c: Color, accent: Color): Color {
    val (hue, sat, _) = hsl(accent); val (_, s, l) = hsl(c)
    return Color.hsl(hue, (if (sat < .3f) s * .12f else s).coerceIn(0f, 1f), l)
}

fun paletteFor(t: ThemeName): Palette = if (t == ThemeName.Teal) TEAL else with(TEAL) {
    fun m(c: Color) = tint(c, t.accent)
    Palette(t.accent, m(ink), m(bg), m(dim), m(line), m(surf), m(glowA), m(glowB), m(soft), m(edge), m(deep), m(mid), m(text), m(track))
}

private fun light(c: Color): Double {
    fun f(v: Float) = if (v <= .03928f) v / 12.92 else ((v + .055) / 1.055).pow(2.4)
    return .2126 * f(c.red) + .7152 * f(c.green) + .0722 * f(c.blue)
}
fun contrast(a: Color, b: Color): Double = (maxOf(light(a), light(b)) + .05) / (minOf(light(a), light(b)) + .05)

val LocalPalette = staticCompositionLocalOf { TEAL }
val Figtree by lazy {
    FontFamily(Font(R.font.figtree_medium, FontWeight.Medium), Font(R.font.figtree_bold, FontWeight.Bold), Font(R.font.figtree_extrabold, FontWeight.ExtraBold))
}
