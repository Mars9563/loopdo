package app.loopdo.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * A colour of light (locked, 2026-12-25): [from] is the light itself, [to] is where it fades to. The case stays
 * graphite, only light has colour, and one thing keeps one colour everywhere.
 */
enum class Hue(val from: Color, val to: Color) {
    BLUE(Color(0xFF4F93FF), Color(0xFF8A5CFF)), CYAN(Color(0xFF25C5EA), Color(0xFF3F7DFF)), TEAL(Color(0xFF2FD6A0), Color(0xFF1A9FD0)),
    LIME(Color(0xFFB4E04A), Color(0xFF2FC58A)), YELLOW(Color(0xFFFFD43A), Color(0xFFFF8A3A)), ORANGE(Color(0xFFFF8636), Color(0xFFFF4A9A)),
    PINK(Color(0xFFF0468C), Color(0xFF9A55FF)), MAGENTA(Color(0xFFD765F2), Color(0xFF6F6BFF)), VIOLET(Color(0xFF8D6BFF), Color(0xFFE05CF0)),
    GREEN(Color(0xFF5FD394), Color(0xFF25A99A)), ICE(Color(0xFFC3D2F2), Color(0xFF7D93C9)), AMBER(Color(0xFFFFB03A), Color(0xFFFF6A3A)),
    CORAL(Color(0xFFFF6F52), Color(0xFFF0468C)), SWITCH(Color(0xFF5B84FF), Color(0xFF5B84FF));

    companion object {
        /** What a habit can have, in the order the editor shows them. */
        val PICK = listOf(BLUE, CYAN, TEAL, LIME, YELLOW, ORANGE, PINK, MAGENTA, VIOLET)
        /** Morning, Midday, Evening, Night: like the sky. */
        val PARTS = listOf(YELLOW, ORANGE, PINK, VIOLET)
        /** Money categories in order, then again from the start. */
        val MONEY = listOf(ORANGE, CYAN, VIOLET, YELLOW, PINK, LIME, MAGENTA, BLUE)
        fun of(key: String?): Hue = entries.firstOrNull { it.name.equals(key, ignoreCase = true) } ?: CYAN
    }

    val key get() = name.lowercase()
}

/** 1 awful … 5 great; 0 = no mood. */
val MOOD_LIGHT = listOf(Color(0xFF5B6070), Color(0xFF4A55E0), Color(0xFFA04BDC), Color(0xFFF0508A), Color(0xFFFF9445), Color(0xFFFFE066))

/** The colour a screen lights its keys, its tab lamp and what is chosen in. */
val LocalAccent = compositionLocalOf { Hue.ICE }
val accent: Hue @Composable get() = LocalAccent.current

/** [share] of [other] in this colour, mixed the way the design's own colours were (plain sRGB, not Oklab like Compose's lerp). */
fun Color.mix(other: Color, share: Float): Color = Color(
    red + (other.red - red) * share, green + (other.green - green) * share, blue + (other.blue - blue) * share, alpha + (other.alpha - alpha) * share,
)
/** Lighter, for words in a colour. */
fun Color.pale(share: Float): Color = mix(Color.White, share)
