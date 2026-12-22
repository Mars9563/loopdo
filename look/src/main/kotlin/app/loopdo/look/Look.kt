package app.loopdo.look

import androidx.compose.ui.unit.Density
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/**
 * The one material of loopdo_ (locked skeuomorphic design, 2026-12-22): near-black grained plates, grooves, sunken
 * wells, keys that press in and light up, lamps and a dot display. This folder is compiled into both the phone and
 * the laptop app, so the two can't drift apart.
 */
object Look {
    // Plates and caps, top to bottom.
    val plate0 = Color(0xFF17181B); val plate1 = Color(0xFF0D0E10)
    val cap0 = Color(0xFF26272C); val cap1 = Color(0xFF17181B)
    val pocket0 = Color(0xFF08090A); val pocket1 = Color(0xFF101114)
    val pale0 = Color(0xFFC9CBD3); val pale1 = Color(0xFFB0B3BD); val paleInk = Color(0xFF17181C); val paleSide = Color(0xFF5C5F69)
    // Light on edges.
    val edge = Color(0x2BFFFFFF); val top = Color(0x1AFFFFFF); val slot = Color(0x21FFFFFF)
    // Words.
    val ink = Color(0xFFD6D8DE); val dim = Color(0xFF9599A3); val lit = Color(0xFFF4F6FD); val say = Color(0xFFA7B7D2)
    // Meaning: green done, blue now and focus, red late, amber waiting.
    val green = Color(0xFF5FD394); val blue = Color(0xFF74AAFF); val hot = Color(0xFFEF8C80); val amber = Color(0xFFF0C274); val focus = Color(0xFFA9B3CF)
    val lateLamp = Color(0xFFA8362D); val missed = Color(0xFFC0554B); val frozen = Color(0xFF3F78C9)
}

/** The type scale. JetBrains Mono on both devices; each app brings its own copy of the font files. */
class LookType(family: FontFamily) {
    val body = TextStyle(fontFamily = family, fontSize = 15.sp, lineHeight = 22.sp, color = Look.ink, fontFeatureSettings = "calt 0, liga 0")
    val key = body.copy(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
    val small = body.copy(fontSize = 13.5.sp, lineHeight = 20.sp)
    val meta = body.copy(fontSize = 13.sp, lineHeight = 18.sp, color = Look.dim)
    val tiny = body.copy(fontSize = 12.sp, lineHeight = 16.sp, color = Look.dim)
    val label = body.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold)
    val pad = body.copy(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em)
    val h2 = body.copy(fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.Bold)
    val title = body.copy(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.03).em)
    val date = body.copy(fontSize = 24.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.045).em, color = Color(0xFFE3E8F5))
    val mark = body.copy(fontSize = 38.sp, lineHeight = 46.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.06).em)
}

val LocalLookType = staticCompositionLocalOf<LookType> { error("LookTheme is missing") }

/** Goes back when a sheet is open: the phone gives its back gesture, the laptop uses Esc and gives nothing. */
val LocalBack = staticCompositionLocalOf<@Composable (() -> Unit) -> Unit> { { } }

@Composable
fun LookTheme(family: FontFamily, back: @Composable (() -> Unit) -> Unit = {}, content: @Composable () -> Unit) {
    val type = remember(family) { LookType(family) }
    CompositionLocalProvider(LocalLookType provides type, LocalBack provides back, content = content)
}

/**
 * For words with a fixed place (the tab names, a selector, the letters over a week): they follow the phone's text size
 * up to [max] and stop there, so none is cut and no key is pushed out. Everything that is read grows all the way.
 */
@Composable
fun Steady(max: Float = 1.3f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    if (d.fontScale <= max) content() else CompositionLocalProvider(LocalDensity provides Density(d.density, max), content = content)
}

val type: LookType @Composable get() = LocalLookType.current

/** The soft light around lit words. */
@Composable
fun glow(alpha: Float = 1f): Shadow? = if (alpha <= 0f) null else
    with(LocalDensity.current) { Shadow(Color(0xFFBECDFF).copy(alpha = .55f * alpha), Offset.Zero, 9.dp.toPx()) }

/** The dark line above words stamped into a cap. */
@Composable
fun stamped(): Shadow = with(LocalDensity.current) { Shadow(Color.Black, Offset(0f, -1.dp.toPx()), 0.5f) }

@Composable
fun Txt(
    text: String, modifier: Modifier = Modifier, style: TextStyle = type.body, color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified, maxLines: Int = Int.MAX_VALUE,
) = Txt(AnnotatedString(text), modifier, style, color, align, maxLines)

@Composable
fun Txt(
    text: AnnotatedString, modifier: Modifier = Modifier, style: TextStyle = type.body, color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified, maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier, style.merge(TextStyle(color = color, textAlign = align)), maxLines = maxLines, overflow = TextOverflow.Ellipsis,
)

/** `late 3 days` → `Late 3 days`: the shared words are lower case, the screens are in sentence case. */
fun String.sentence(): String = replace(starts) { it.value.uppercase() }
private val starts = Regex("^[a-z]|(?<=[.!?] )[a-z]")
