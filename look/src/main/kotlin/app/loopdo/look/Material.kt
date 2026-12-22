package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/**
 * The grain of every plate and cap: one small tile of fixed noise, made once and repeated by the graphics chip.
 * Drawing it costs one filled rectangle, however large the plate is.
 */
private val grain: ShaderBrush by lazy {
    val n = 128
    val tile = ImageBitmap(n, n)
    val canvas = Canvas(tile)
    val rnd = Random(7)
    val points = List(8) { mutableListOf<Offset>() }
    for (y in 0 until n) for (x in 0 until n) points[rnd.nextInt(points.size)] += Offset(x + .5f, y + .5f)
    points.forEachIndexed { i, p ->
        val light = i >= points.size / 2
        val a = (if (light) i - points.size / 2 else i) * .011f
        canvas.drawPoints(PointMode.Points, p, Paint().apply { color = (if (light) Color.White else Color.Black).copy(alpha = if (light) a else a * 2.2f); strokeWidth = 1f; isAntiAlias = false })
    }
    ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
}

private fun DrawScope.round(brush: Brush, r: Float, grow: Float = 0f, down: Float = 0f) =
    drawRoundRect(brush, Offset(-grow, -grow + down), Size(size.width + 2 * grow, size.height + 2 * grow), CornerRadius(r + grow))

private fun DrawScope.round(color: Color, r: Float, grow: Float = 0f, down: Float = 0f) =
    drawRoundRect(color, Offset(-grow, -grow + down), Size(size.width + 2 * grow, size.height + 2 * grow), CornerRadius(r + grow))

/** A thin line just inside the top edge that fades out down the corners: the light on a raised edge. */
private fun DrawScope.lip(brush: Brush, r: Float, w: Float) =
    drawRoundRect(brush, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius((r - w / 2).coerceAtLeast(0f)), style = Stroke(w))

/** A flat plate: header, footer, navigation, a sheet. */
fun Modifier.plate(radius: Dp = 0.dp, top: Color = Look.plate0, bottom: Color = Look.plate1, light: Boolean = true): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(top, bottom))
    val lip = Brush.verticalGradient(0f to Look.edge, 1f to Color.Transparent, endY = maxOf(r, 2 * w))
    onDrawBehind {
        round(ground, r); round(grain, r)
        if (light) { if (r == 0f) drawRect(Look.edge, size = Size(size.width, w)) else lip(lip, r, w) }
    }
}

/** A raised cap: keys, pads. [lift] 1 = standing up, 0 = pressed into the plate. */
fun Modifier.cap(radius: Dp = 11.dp, top: Color = Look.cap0, bottom: Color = Look.cap1, light: Color = Look.top, lift: Float = 1f, tall: Boolean = false): Modifier = this
    .then(if (lift > 0f) Modifier.dropShadow(RoundedCornerShape(radius), Shadow(radius = if (tall) 13.dp else 5.dp, color = Color.Black, offset = DpOffset(0.dp, (if (tall) 6.dp else 3.dp) * lift), alpha = .68f * lift)) else Modifier)
    .drawWithCache {
        val r = radius.toPx(); val w = 1.dp.toPx()
        val ground = Brush.verticalGradient(listOf(top, bottom))
        val lip = Brush.verticalGradient(0f to light, 1f to Color.Transparent, endY = maxOf(r, 2 * w))
        onDrawBehind { round(Color.Black, r, grow = w); round(ground, r); round(grain, r); lip(lip, r, w) }
    }

/** The pale key: a light cap on a grey side; [down] 0..1 is how far it is pressed. */
internal fun Modifier.paleCap(radius: Dp, down: () -> Float): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(Look.pale0, Look.pale1))
    val lip = Brush.verticalGradient(0f to Color(0x66FFFFFF), 1f to Color.Transparent, endY = r)
    onDrawBehind {
        round(Color.Black.copy(alpha = .5f), r, grow = w, down = 3 * w * (1 - down()) + 3 * w)
        round(Look.paleSide, r, grow = w, down = 2.5f * w * (1 - down()) + w * .5f)
        round(ground, r); round(grain, r); lip(lip, r, w)
    }
}

/** Something let into the plate: a well, a slot, a lit key, the display. */
fun Modifier.sunk(radius: Dp = 12.dp, top: Color = Color.Black, bottom: Color = top, rim: Color = Look.edge): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(top, bottom))
    val below = Brush.verticalGradient(0f to Color.Transparent, .6f to Color.Transparent, 1f to rim)
    val shade = Brush.verticalGradient(0f to Color(0xCC000000), 1f to Color.Transparent, endY = 6 * w)
    onDrawBehind {
        drawRoundRect(below, Offset(0f, w), size, CornerRadius(r), style = Stroke(w))
        round(ground, r); round(shade, r)
    }
}

/** The dark floor the pads and rows lie on. */
fun Modifier.pocket(radius: Dp = 0.dp): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(Look.pocket0, Look.pocket1))
    val shade = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 14 * w)
    val below = Brush.verticalGradient(0f to Color.Transparent, .8f to Color.Transparent, 1f to Look.edge)
    onDrawBehind { if (r > 0f) drawRoundRect(below, Offset(0f, w), size, CornerRadius(r), style = Stroke(w)); round(ground, r); round(shade, r) }
}

/** The groove between two rows, drawn on the lower row's top edge. */
fun Modifier.groove(on: Boolean = true): Modifier = if (!on) this else drawBehind {
    val w = 1.dp.toPx()
    drawRect(Color.Black, Offset(0f, -w), Size(size.width, 2 * w))
    drawRect(Color(0x16FFFFFF), Offset(0f, w), Size(size.width, w))
}

/** The ring around what the keyboard is on (laptop). */
fun Modifier.focusRing(on: Boolean, radius: Dp): Modifier = if (!on) this else drawBehind {
    val w = 2.dp.toPx()
    drawRoundRect(Look.focus, Offset(-2 * w, -2 * w), Size(size.width + 4 * w, size.height + 4 * w), CornerRadius(radius.toPx() + 2 * w), style = Stroke(w))
}

/**
 * How far something is pressed, 0..1. Every press is played to the end, so a quick tap is seen too: down in 50 ms,
 * back with a small spring.
 */
@Composable
fun pressed(source: InteractionSource): State<Float> {
    val a = remember { Animatable(0f) }
    LaunchedEffect(source) {
        source.interactions.collect { i ->
            when (i) {
                is PressInteraction.Press -> a.animateTo(1f, tween(50))
                is PressInteraction.Release, is PressInteraction.Cancel -> a.animateTo(0f, spring(dampingRatio = .5f, stiffness = 900f))
            }
        }
    }
    return a.asState()
}

/** Sinks to [to] of its size while pressed. */
fun Modifier.sinks(press: State<Float>, to: Float = .96f): Modifier = graphicsLayer {
    val s = 1f - (1f - to) * press.value
    scaleX = s; scaleY = s
}
