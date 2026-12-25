package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * The grain of every plate and cap: one small tile of fixed noise, made once and repeated by the graphics chip.
 * Drawing it costs one filled shape, however large the plate is.
 */
internal val grain: ShaderBrush by lazy {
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

// ---- light ----

/** A straight fade at [deg] degrees as the design files count them: 180 runs down, 195 down and a little to the left. */
internal fun fade(deg: Float, size: Size, vararg stops: Pair<Float, Color>, at: Offset = Offset.Zero): Brush {
    val a = deg * PI.toFloat() / 180; val dx = sin(a); val dy = -cos(a); val l = (abs(size.width * dx) + abs(size.height * dy)) / 2
    val c = Offset(at.x + size.width / 2, at.y + size.height / 2)
    return Brush.linearGradient(*stops, start = Offset(c.x - dx * l, c.y - dy * l), end = Offset(c.x + dx * l, c.y + dy * l))
}

/** An oval light inside [path], [rx] wide and [ry] high around ([cx], [cy]). Worked out once, drawn without cutting anything. */
internal fun oval(path: Path, cx: Float, cy: Float, rx: Float, ry: Float, vararg stops: Pair<Float, Color>): DrawScope.() -> Unit {
    if (rx <= 0f || ry <= 0f) return {}
    val k = ry / rx
    val light = Brush.radialGradient(*stops, center = Offset(cx, cy), radius = rx)
    // The path is squeezed the other way first, so stretching the round light back into an oval puts the path where it was.
    val flat = Path().apply { addPath(path); transform(Matrix().apply { translate(0f, cy); scale(1f, 1f / k); translate(0f, -cy) }) }
    return { withTransform({ scale(1f, k, Offset(cx, cy)) }) { drawPath(flat, light) } }
}

/** A soft shadow (or glow) under a small part, in a few thin steps: no blur, so it can move every frame. */
internal fun DrawScope.soft(size: Size, r: Float, pill: Boolean, at: Offset, blur: Float, color: Color, spread: Float = 0f, steps: Int = 5) {
    val each = color.copy(alpha = 1f - Math.pow((1f - color.alpha).toDouble().coerceAtLeast(.001), 1.0 / steps).toFloat())
    for (k in 0 until steps) drawPath(box(size, r, pill, spread + blur * (.5f - k / (steps - 1f)) * .9f, at), each)
}

/** The light on a raised edge: bright on top, faint down the sides and along the bottom. */
private fun CacheDrawScope.rim(r: Float, pill: Boolean, w: Float, top: Color, side: Color, bottom: Color = side): DrawScope.() -> Unit {
    val line = box(size, r, pill, -w / 2)
    val e = (r / size.height).coerceIn(.02f, .5f)
    val light = Brush.verticalGradient(0f to top, e to side, 1f - e to side, 1f to bottom)
    return { drawPath(line, light, style = Stroke(w)) }
}

// ---- grounds ----

/** A flat plate: header, footer, navigation, a sheet. */
fun Modifier.plate(radius: Dp = 0.dp, top: Color = Look.plate0, bottom: Color = Look.plate1, light: Boolean = true): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(top, bottom))
    val shape = box(size, r); val edge = rim(r, false, w, Look.edge, Color.Transparent)
    onDrawBehind {
        drawPath(shape, ground); drawPath(shape, grain)
        if (light) { if (r == 0f) drawRect(Look.edge, size = Size(size.width, w)) else edge() }
    }
}

/** A raised graphite cap: pads, day tiles. [lift] 1 = standing up, 0 = pressed into the plate. */
fun Modifier.cap(radius: Dp = 11.dp, top: Color = Look.cap0, bottom: Color = Look.cap1, light: Color = Look.top, lift: Float = 1f, tall: Boolean = false, pill: Boolean = false): Modifier = this
    .then(if (lift > 0f) Modifier.dropShadow(Soft(radius, pill), Shadow(radius = if (tall) 13.dp else 5.dp, color = Color.Black, offset = DpOffset(0.dp, (if (tall) 6.dp else 3.dp) * lift), alpha = .68f * lift)) else Modifier)
    .drawWithCache {
        val r = radius.toPx(); val w = 1.dp.toPx()
        val ground = Brush.verticalGradient(listOf(top, bottom)); val sheen = fade(168f, size, 0f to Color(0x12FFFFFF), .34f to Color.Transparent)
        val shape = box(size, r, pill); val out = box(size, r, pill, w); val edge = rim(r, pill, w, light, Color.Transparent)
        onDrawBehind { drawPath(out, Color.Black); drawPath(shape, ground); drawPath(shape, grain); drawPath(shape, sheen); edge() }
    }

/** A satin metal key with a glint at its top right (locked, 2026-12-25). */
fun Modifier.metal(radius: Dp = 22.dp, pill: Boolean = true): Modifier = this
    .dropShadow(Soft(radius, pill), Shadow(radius = 9.dp, color = Color.Black, offset = DpOffset((-1.5).dp, 4.5.dp), alpha = .78f))
    .drawWithCache {
        val r = radius.toPx(); val d = 1.dp.toPx(); val shape = box(size, r, pill); val out = box(size, r, pill, .5f * d)
        val ground = fade(195f, size, 0f to Color(0xFF5A5C65), .45f to Color(0xFF3C3E47), 1f to Color(0xFF26282F))
        val glint = oval(shape, size.width - 20 * d, 0f, 34 * d, 13 * d, 0f to Color(0x42FFFFFF), 1f to Color.Transparent)
        val edge = rim(r, pill, d, Color(0x5CF0F3FF), Color(0x14F0F3FF), Color(0x1FF0F3FF))
        onDrawBehind { drawPath(out, Color.Black); drawPath(shape, ground); drawPath(shape, grain); glint(); edge() }
    }

/** A round metal key: a dished top in a bright rim. [glow] = the light around a power key that is on. */
fun Modifier.roundMetal(glow: Color? = null): Modifier = this
    .then(if (glow != null) Modifier.drawBehind { val c = center.copy(y = center.y + 1.dp.toPx()); val r = size.minDimension / 2 + 14.dp.toPx(); drawCircle(Brush.radialGradient(.6f to glow.copy(alpha = .26f), .72f to glow.copy(alpha = .12f), .84f to glow.copy(alpha = .04f), 1f to Color.Transparent, center = c, radius = r), r, c) } else Modifier)
    .dropShadow(Soft(999.dp), Shadow(radius = 7.dp, color = Color.Black, offset = DpOffset((-1).dp, 4.dp), alpha = .75f))
    .drawWithCache {
        val d = 1.dp.toPx(); val r = size.minDimension / 2; val h = size.minDimension; val center = Offset(size.width / 2, size.height / 2)
        val ground = Brush.verticalGradient(listOf(Color(0xFF666A78), Color(0xFF1C1D24)))
        val top = Path().apply { addOval(androidx.compose.ui.geometry.Rect(center, r)) }
        val dish = oval(top, center.x, h * .62f, h * .7965f, h * .7965f, 0f to Color(0xFF4A4D59), .58f to Color(0xFF2A2C35), .6f to Color.Transparent)
        val edge = rim(r, false, d, Color(0x5CF0F3FF), Color(0x14F0F3FF), Color(0x1FF0F3FF))
        onDrawBehind { drawCircle(Color.Black, r + .5f * d); drawCircle(ground, r); dish(); edge() }
    }

/** The pale key: light metal with a strip of the screen's colour at its left edge that widens while it is pressed. */
internal fun Modifier.paleCap(radius: Dp, light: Color, down: () -> Float): Modifier = this
    .dropShadow(Soft(radius, true), Shadow(radius = 12.dp, color = Color.Black, offset = DpOffset((-3).dp, 7.dp), alpha = .7f))
    .drawWithCache {
        val r = radius.toPx(); val d = 1.dp.toPx(); val shape = box(size, r, true)
        val under = box(size, r, true, d); val strip = box(size, r, true, -.5f * d)
        val ground = fade(195f, size, 0f to Color(0xFFD0D2D8), .45f to Color(0xFFA9ABB2), 1f to Color(0xFF8A8C94))
        val glint = oval(shape, size.width - 20 * d, 0f, 40 * d, 15 * d, 0f to Color(0xCCFFFFFF), 1f to Color.Transparent)
        val shine = oval(shape, 14 * d, size.height * .55f, 22 * d, 30 * d, 0f to light.copy(alpha = .38f), 1f to Color.Transparent)
        val edge = rim(r, true, d, Color.White, Color(0x33FFFFFF), Color(0x59000000))
        onDrawBehind {
            val out = -(5 + 4 * down()) * d
            soft(size, r, true, Offset(out - 3 * d, 0f), 10 * d, light.copy(alpha = .55f), -4 * d)
            translate(out) { drawPath(under, Color.Black); drawPath(strip, light) }
            drawPath(shape, ground); drawPath(shape, grain); shine(); glint(); edge()
        }
    }

/** Something let into the plate: a well, a slot, the display. */
fun Modifier.sunk(radius: Dp = 16.dp, top: Color = Color(0xFF07080C), bottom: Color = top, rim: Color = Look.edge, pill: Boolean = false): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx()
    val ground = Brush.verticalGradient(listOf(top, bottom)); val shape = box(size, r, pill); val line = box(size, r, pill, 0f, Offset(0f, w))
    val below = Brush.verticalGradient(0f to Color.Transparent, .6f to Color.Transparent, 1f to rim)
    val shade = Brush.verticalGradient(0f to Color(0xCC000000), 1f to Color.Transparent, endY = 6 * w)
    onDrawBehind { drawPath(line, below, style = Stroke(w)); drawPath(shape, ground); drawPath(shape, shade) }
}

/** A chosen key: pressed in, dark, and lit from below in [light]. */
internal fun Modifier.litWell(light: Color, radius: Dp = 22.dp, pill: Boolean = true): Modifier = sunk(radius, Color(0xFF0B0C11), rim = Look.edge, pill = pill).drawWithCache {
    val r = radius.toPx(); val d = 1.dp.toPx(); val shape = box(size, r, pill); val inner = box(size, r, pill, -.75f * d)
    val glow = oval(shape, size.width / 2, size.height * 1.3f, size.width * .9f, size.height * 1.2f, 0f to light.copy(alpha = .62f), .72f to Color.Transparent)
    val line = Brush.verticalGradient(.72f to Color.Transparent, 1f to light)
    onDrawBehind { glow(); drawPath(inner, line, style = Stroke(1.5f * d)) }
}

/** The dark floor the pads and rows lie on. */
fun Modifier.pocket(radius: Dp = 0.dp): Modifier = drawWithCache {
    val r = radius.toPx(); val w = 1.dp.toPx(); val shape = box(size, r); val line = box(size, r, false, 0f, Offset(0f, w))
    val ground = Brush.verticalGradient(listOf(Look.pocket0, Look.pocket1))
    val shade = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 14 * w)
    val below = Brush.verticalGradient(0f to Color.Transparent, .8f to Color.Transparent, 1f to Look.edge)
    onDrawBehind { if (r > 0f) drawPath(line, below, style = Stroke(w)); drawPath(shape, ground); drawPath(shape, shade) }
}

/** A small lit screen: near-black glass with light rising from its bottom edge. */
fun Modifier.lcd(hue: Hue, radius: Dp = 13.dp, light: Boolean = true): Modifier = drawWithCache {
    val r = radius.toPx(); val d = 1.dp.toPx(); val shape = box(size, r); val w = size.width; val h = size.height
    val hole = box(size, r, false, 1.5f * d); val lip = box(size, r, false, 2 * d, Offset(0f, d)); val inner = box(size, r, false, -.75f * d)
    val far = oval(shape, w / 2, h * 1.08f, w * .9f, h * .34f, 0f to hue.to.copy(alpha = .75f), 1f to Color.Transparent)
    val near = oval(shape, w / 2, h * 1.12f, w * 1.2f, h * .6f, 0f to hue.from.copy(alpha = .58f), .7f to Color.Transparent)
    val line = Brush.verticalGradient((1f - minOf(1f, 1.6f * r / h)) to Color.Transparent, 1f to hue.from.pale(.2f))
    val shade = Brush.verticalGradient(0f to Color(0xD9000000), 1f to Color.Transparent, endY = 8 * d)
    onDrawBehind {
        drawPath(lip, Color(0x2BE2E8FF)); drawPath(hole, Color.Black); drawPath(shape, Color(0xFF0A0C13))
        if (light) { far(); near() }
        drawPath(shape, shade); if (light) drawPath(inner, line, style = Stroke(1.5f * d))
    }
}

/** The groove between two rows, drawn on the lower row's top edge. */
fun Modifier.groove(on: Boolean = true): Modifier = if (!on) this else drawBehind {
    val w = 1.dp.toPx()
    drawRect(Color.Black, Offset(0f, -w), Size(size.width, 2 * w))
    drawRect(Color(0x16FFFFFF), Offset(0f, w), Size(size.width, w))
}

/** The ring around what the keyboard is on (laptop). */
fun Modifier.focusRing(on: Boolean, radius: Dp, pill: Boolean = false): Modifier = if (!on) this else drawBehind {
    val w = 2.dp.toPx()
    drawPath(box(size, radius.toPx(), pill, 2 * w), Look.focus, style = Stroke(w))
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
