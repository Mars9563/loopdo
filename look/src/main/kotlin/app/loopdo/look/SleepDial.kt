package app.loopdo.look

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private const val R = 104f
private const val TURN = 2 * PI.toFloat()

/**
 * Last night on a day's ring: the moon where you fell asleep, the sun where you woke up, both to be dragged in steps
 * of five minutes. [bed] and [wake] are minutes after midnight. [fits] = whether such a night can be written down.
 */
@Composable
fun SleepDial(bed: Int, wake: Int, head: String, sub: String, fits: (Int, Int) -> Boolean, modifier: Modifier = Modifier, onChange: (bed: Int, wake: Int) -> Unit) {
    val now by rememberUpdatedState(bed to wake); val change by rememberUpdatedState(onChange); val may by rememberUpdatedState(fits)
    val measure = rememberTextMeasurer(); val style = tagStyle(); val moon = rememberVectorPainter(Icons.moon); val sun = rememberVectorPainter(Icons.sun); val white = remember { ColorFilter.tint(Color.White) }
    val click = rememberClick()
    Box(modifier.widthIn(max = 340.dp).fillMaxWidth().aspectRatio(1f), Alignment.Center) {
        Spacer(
            Modifier.fillMaxSize().semantics { contentDescription = "$head, $sub. Drag the moon and the sun, or use the keys below" }
                .pointerInput(Unit) {
                    fun at(m: Int): Offset { val a = m / 1440f * TURN; val k = size.width / 300f; return Offset((150 + sin(a) * R) * k, (150 - cos(a) * R) * k) }
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false); val reach = 27.dp.toPx()
                        val toBed = (down.position - at(now.first)).getDistance(); val toWake = (down.position - at(now.second)).getDistance()
                        if (minOf(toBed, toWake) > reach) return@awaitEachGesture
                        val moonHeld = toBed < toWake; down.consume()
                        drag(down.id) { c ->
                            c.consume()
                            val a = (atan2(c.position.x - size.width / 2f, -(c.position.y - size.height / 2f)) + TURN) % TURN; val m = (a / TURN * 288).roundToInt() * 5 % 1440
                            val (b, w) = now; val nb = if (moonHeld) m else b; val nw = if (moonHeld) w else m
                            if ((nb != b || nw != w) && may(nb, nw)) { click(); change(nb, nw) }
                        }
                    }
                }
                .drawWithCache {
                    val k = size.width / 300f; val q = Offset(150f, 150f); val length = ((wake - bed + 1440) % 1440) / 4f; val start = bed / 4f - 90
                    fun on(m: Int, r: Float) = (m / 1440f * TURN).let { Offset(150 + sin(it) * r, 150 - cos(it) * r) }
                    val box = Offset(150 - R, 150 - R); val ring = Size(2 * R, 2 * R)
                    // The light runs the way the picture does: from the moon's violet at the top left to the morning at the bottom right.
                    val light = Brush.linearGradient(0f to Color(0xFF6D5CFF), .55f to Color(0xFFB45CF5), 1f to Color(0xFFFFB35C), start = on(bed, R).let { Offset(minOf(it.x, on(wake, R).x), minOf(it.y, on(wake, R).y)) }, end = on(wake, R).let { Offset(maxOf(it.x, on(bed, R).x), maxOf(it.y, on(bed, R).y)) })
                    val soft = halo(9 * k) { scale(k, Offset.Zero) { drawArc(light, start, length, false, box, ring, style = Stroke(34f, cap = StrokeCap.Round)) } }.apply { alpha = .5f }
                    onDrawBehind {
                        scale(k, Offset.Zero) {
                            drawCircle(Color.Black, R, q, style = Stroke(42f)); drawCircle(Color(0xFF14161E), R, q, style = Stroke(37f)); drawCircle(Color(0x29FFFFFF), R + 21, q, style = Stroke(1f))
                            for (i in 0 until 48) drawLine(GRID, on(i * 30, 134f), on(i * 30, if (i % 2 == 1) 137f else 140f), 1f)
                        }
                        drawLayer(soft)
                        scale(k, Offset.Zero) {
                            drawArc(light, start, length, false, box, ring, style = Stroke(32f, cap = StrokeCap.Round))
                            listOf(on(bed, R) to moon, on(wake, R) to sun).forEach { (c, p) ->
                                drawCircle(Color(0x80000000), 17f, Offset(c.x, c.y + 2)); drawCircle(METAL(c.y - 16, c.y + 16), 16f, c); drawCircle(FACE(c.y - 13.5f, c.y + 13.5f), 13.5f, c)
                                translate(c.x - 9, c.y - 9) { with(p) { draw(Size(18f, 18f), colorFilter = white) } }
                            }
                        }
                        listOf(0 to "00", 360 to "06", 720 to "12", 1080 to "18").forEach { (m, t) -> on(m, 72f).let { tag(measure, style, Tag(t, it.x, it.y + 4), k) } }
                    }
                },
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Txt(head, style = type.date.copy(fontSize = 26.5.sp, lineHeight = 33.sp, letterSpacing = (-.06).em, color = Color(0xFFEFE6FF), shadow = Shadow(Color(0xFF8D6BFF), blurRadius = 36f)))
            Txt(sub, style = type.meta)
        }
    }
}

/** The small click under a finger at every step. */
@Composable
private fun rememberClick(): () -> Unit { val h = LocalHapticFeedback.current; return { h.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) } }

/** A time with a key on each side. */
@Composable
fun TimeKeys(label: String, time: String, modifier: Modifier = Modifier, onLess: () -> Unit, onMore: () -> Unit) = Column(modifier, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
    Txt(label, style = type.meta)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        RoundKey(Icons.minus, "$label, earlier", onClick = onLess)
        Txt(time, Modifier.widthIn(min = 54.dp), type.key.copy(fontSize = 16.8.sp), align = TextAlign.Center, maxLines = 1)
        RoundKey(Icons.plus, "$label, later", onClick = onMore)
    }
}
