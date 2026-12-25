package app.loopdo.look

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow as BoxShadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.client.life.long
import app.loopdo.screens.words
import io.ktor.client.request.get
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The colours a book can be bound in. */
enum class Cloth(val color: Color) {
    OXBLOOD(Color(0xFF7C2830)), RUST(Color(0xFFA4502A)), OCHRE(Color(0xFFA87C2A)), MOSS(Color(0xFF33684A)), TEAL(Color(0xFF1F6871)), SKY(Color(0xFF3D75A6)),
    NAVY(Color(0xFF28478A)), PLUM(Color(0xFF5F3F88)), ROSE(Color(0xFFA24A6C)), BONE(Color(0xFFCBC5B3)), SLATE(Color(0xFF4E5667));
    val key get() = name.lowercase()
    internal val ink get() = if (this == BONE) Color(0xFF26231C) else Color(0xFFE9E2CF)
    companion object {
        fun of(key: String?): Cloth = entries.firstOrNull { it.key == key } ?: TEAL
        /** The order of a shelf sorted by colour. */
        val RAINBOW = listOf(OXBLOOD, ROSE, RUST, OCHRE, BONE, MOSS, TEAL, SKY, NAVY, PLUM, SLATE)
    }
}

/** A book as it stands in the room; one read twice stands there twice. [book] gives it its own height and its own picture, always the same ones. */
data class Bound(val id: String, val title: String, val author: String?, val pages: Int, val cloth: Cloth, val book: String = id) {
    /** How thick its spine is and how tall it stands, in dp. */
    val thick: Int get() = (15 + pages / 17f).coerceIn(23f, 50f).roundToInt()
    val tall: Int get() = 132 + book.sumOf { it.code } * 7 % 26
    internal val picture: Int get() = Math.floorMod(book.fold(7) { a, c -> a * 31 + c.code }, 4)
}

/** The serif of covers and spines. */
val LocalBookFont = staticCompositionLocalOf<FontFamily> { FontFamily.Serif }
@Composable
private fun print(size: Float, cloth: Cloth): TextStyle = type.body.copy(
    fontFamily = LocalBookFont.current, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = (size * 1.27f).sp, letterSpacing = 0.sp, color = cloth.ink,
    shadow = if (cloth == Cloth.BONE) null else Shadow(Color(0x80000000), Offset(0f, with(LocalDensity.current) { 1.dp.toPx() }), 1.5f),
)

private val FOIL = Color(0x99E2C88C)

/** The front of a book. [part] = how far it is read: the ribbon hangs that far down; null = no ribbon. */
@Composable
fun Cover(b: Bound, modifier: Modifier = Modifier, small: Boolean = false, part: Float? = null) {
    val w = if (small) 58.dp else 128.dp; val h = if (small) 86.dp else 190.dp
    Box(modifier.padding(end = if (small) 3.dp else 7.dp, bottom = if (small) 2.dp else 4.dp).size(w, h).dropShadow(Soft(4.dp), BoxShadow(radius = if (small) 9.dp else 20.dp, color = Color.Black, offset = DpOffset(0.dp, if (small) 6.dp else 14.dp), alpha = .72f)).drawWithCache {
        val d = 1.dp.toPx(); val r = if (small) 4 * d else 6 * d; val l = 3 * d; val face = box(size, l, r, r, l); val gold = if (b.cloth == Cloth.BONE) Color(0xFF5D5236) else Color(0xFFD9BF86)
        val spine = Brush.horizontalGradient(0f to Color(0x80000000), 2 / 128f to Color(0x80000000), 3 / 128f to Color(0x21FFFFFF), 5 / 128f to Color(0x21FFFFFF), 8 / 128f to Color(0x59000000), 10 / 128f to Color(0x59000000), 13 / 128f to Color.Transparent)
        val sheen = fade(115f, size, 0f to Color(0x1AFFFFFF), .45f to Color.Transparent); val edge = if (small) listOf(3f to Color(0xFF101114), 2f to Color(0xFFBDB8AA)) else listOf(7f to Color(0xFF101114), 6f to Color(0xFFC5C0B2), 5f to Color(0xFF8C887D), 4f to Color(0xFFBDB8AA))
        onDrawBehind {
            edge.forEach { (o, c) -> drawPath(box(size, l, r, r, l, grow = if (small) 0f else -d * .5f, at = Offset(o * d, (o * .6f + .4f) * d)), c) }
            drawPath(face, b.cloth.color); drawPath(face, sheen); drawPath(face, grain); drawPath(face, spine)
            if (!small) translate(size.width / 2 - 35 * d + 3 * d, size.height - 83 * d) { scale(70 / 60f * d, Offset.Zero) { picture(b.picture, gold.copy(alpha = .75f)) } }
        }
    }.semantics(mergeDescendants = true) { contentDescription = b.title + b.author?.let { ", $it" }.orEmpty() }) {
        Steady(1f) {
            Column(if (small) Modifier.padding(10.dp, 7.dp, 5.dp, 5.dp) else Modifier.padding(18.dp, 16.dp, 26.dp, 84.dp)) {
                Txt(b.title, style = if (small) print(9.3f, b.cloth) else print(16.3f, b.cloth), maxLines = if (small) 5 else 3)
                if (!small) b.author?.let { Txt(it, Modifier.padding(top = 6.dp), print(11.5f, b.cloth).copy(fontWeight = FontWeight.Medium, color = b.cloth.ink.copy(alpha = .85f), shadow = null), maxLines = 2) }
            }
        }
        part?.let { p ->
            val x by animateFloatAsState(p.coerceIn(0f, 1f), tween(600), label = "ribbon")
            Spacer(Modifier.align(Alignment.TopEnd).padding(end = if (small) 7.dp else 14.dp).width(if (small) 6.dp else 11.dp).fillMaxHeight().drawBehind {
                val d = 1.dp.toPx(); val y = -2 * d + if (small) (8 + x * 74) * d else (16 + x * 168) * d; val cut = if (small) 3 * d else 6 * d
                val ribbon = Path().apply { moveTo(0f, -2 * d); lineTo(size.width, -2 * d); lineTo(size.width, y); lineTo(size.width / 2, y - cut); lineTo(0f, y); close() }
                translate(0f, 2 * d) { drawPath(ribbon, Color(0x73000000)) }
                drawPath(ribbon, Brush.horizontalGradient(0f to Color(0xFF8E2F2C), .45f to Color(0xFFCF5A50), 1f to Color(0xFF93322E)))
            })
        }
    }
}

/** The four pictures a cover can carry, in a box of 60. */
private fun DrawScope.picture(n: Int, c: Color) {
    val line = Stroke(1.5f)
    when (n) {
        0 -> listOf(8f, 14f, 20f, 26f).forEach { drawCircle(c, it, Offset(30f, 30f), style = line) }
        1 -> for (i in 0..4) drawPath(Path().apply { moveTo(4f, 16f + i * 8); relativeQuadraticTo(13f, -9f, 26f, 0f); relativeQuadraticTo(13f, 9f, 26f, 0f) }, c, style = line)
        2 -> for (i in 0..5) drawLine(c, Offset(30f, 6f), Offset(6 + i * 9.6f, 54f), 1.5f)
        else -> { drawCircle(c, 11f, Offset(38f, 20f), style = line); drawPath(Path().apply { moveTo(4f, 50f); lineTo(22f, 26f); lineTo(34f, 42f); lineTo(42f, 33f); lineTo(56f, 50f); close() }, c, style = line) }
    }
}

// ---- words down a spine ----

/** [em] = the room an upright letter takes downwards: its own size, not the line it stands on. */
private class Piece(val text: TextLayoutResult, val turned: Boolean, private val em: Float) { val long get() = if (turned) text.size.width.toFloat() else em; val above get() = (text.size.height - em) / 2; val wide get() = (if (turned) text.size.height else text.size.width).toFloat() }

private fun upright(c: Char) = c.code >= 0x2E80 && c !in "ー〜～…（）「」『』【】〈〉《》［］｛｝：；＝－"

/** [text] as pieces that follow each other downwards: Japanese letter by letter and upright, everything else lying on its side. */
private fun column(m: TextMeasurer, text: String, style: TextStyle, px: (TextStyle) -> Float): List<Piece> {
    val em = px(style) * 1.04f; val out = mutableListOf<Piece>(); var run = StringBuilder()
    fun end() { if (run.isNotEmpty()) { out += Piece(m.measure(run.toString(), style, softWrap = false, maxLines = 1), true, em); run = StringBuilder() } }
    text.forEach { c -> if (upright(c)) { end(); out += Piece(m.measure(c.toString(), style), false, em) } else run.append(c) }
    end(); return out
}

/** The title down the middle of a spine, on two lines if it is long and the spine is thick, cut short with "…" if it must be. */
private fun spineWords(m: TextMeasurer, title: String, style: TextStyle, thick: Int, room: Float, px: (TextStyle) -> Float): List<List<Piece>> {
    fun long(l: List<Piece>) = l.sumOf { it.long.toDouble() }.toFloat()
    val size = style.fontSize
    val st = if (title.length <= 13) style else style.copy(fontSize = size * if (thick > 33) .95f else .9f)
    val whole = column(m, title, st, px); if (long(whole) <= room) return listOf(whole)
    fun cut(t: String): List<Piece> { var s = t; while (s.length > 1) { val c = column(m, s.trimEnd() + "…", st, px); if (long(c) <= room) return c; s = s.dropLast(1) }; return column(m, "…", st, px) }
    if (thick <= 33) return listOf(cut(title))
    val at = title.indices.filter { title[it] == ' ' }.ifEmpty { listOf(title.length / 2) }.minBy { abs(it - title.length / 2) }
    return listOf(title.substring(0, at).trim(), title.substring(at).trim()).map { column(m, it, st, px).let { c -> if (long(c) <= room) c else cut(it) } }
}

private fun DrawScope.words(lines: List<List<Piece>>, at: Offset, s: Size) {
    val gap = 1.dp.toPx(); val all = lines.sumOf { l -> l.maxOf { it.wide }.toDouble() }.toFloat() - gap * 4 * (lines.size - 1); var x = at.x + (s.width + all) / 2 // the first line stands at the right
    lines.forEach { l ->
        val wide = l.maxOf { it.wide }; var y = at.y + (s.height - l.sumOf { it.long.toDouble() }.toFloat()) / 2
        l.forEach { p ->
            val left = x - wide + (wide - p.wide) / 2
            if (p.turned) withTransform({ translate(left + p.wide, y); rotate(90f, Offset.Zero) }) { drawText(p.text) } else drawText(p.text, topLeft = Offset(left, y - p.above))
            y += p.long
        }
        x -= wide - gap * 4
    }
}

/** A spine at [at]. [s] is its size, [small] one of a whole wall of them, without words. */
private fun DrawScope.spine(b: Bound, at: Offset, s: Size, small: Boolean, out: Boolean = false) {
    val d = 1.dp.toPx(); val r = (if (small) 1.5f else 3f) * d; val shape = box(s, r, r, d, d, at = at)
    for (k in 1..3) drawPath(box(s, r, at = Offset(at.x + k * d, at.y + k * .7f * d)), Color(0x47000000))
    drawPath(box(s, r, r, d, d, grow = .5f * d, at = at), Color.Black); drawPath(shape, if (out) b.cloth.color.pale(.28f) else b.cloth.color); if (!small) drawPath(shape, grain)
    drawPath(shape, Brush.horizontalGradient(0f to Color(0x8C000000), .27f to Color(0x33FFFFFF), .5f to Color(0x0AFFFFFF), 1f to Color(0x8C000000), startX = at.x, endX = at.x + s.width))
    fun band(y: Float, h: Float) = drawRect(FOIL, Offset(at.x, at.y + y * d), Size(s.width, h * d))
    if (small) { band(7f, 1f); band(s.height / d - 9, 1f) } else { band(9f, 1.5f); band(13f, 1f); band(s.height / d - 15, 1.5f) }
}

// ---- the bookcase ----

/** A row of books on one board. */
class Board(val books: List<Bound>, /** The words on its front edge: a bold one and a quiet one. */ val plate: Pair<String, String>? = null, /** Empty places drawn as dashes: books still to come. */ val places: Int = 0)

/** Cuts a run of books into boards of [room] dp; the last board carries [plate]. */
fun boards(books: List<Bound>, room: Float, scale: Float = 1f, plate: Pair<String, String>? = null, places: Int = 0): List<Board> {
    val rows = mutableListOf(mutableListOf<Bound>()); var x = 0f
    books.forEach { b -> val w = b.thick * scale + 1; if (x + w > room && rows.last().isNotEmpty()) { rows += mutableListOf<Bound>(); x = 0f }; rows.last() += b; x += w }
    val fit = minOf(places, ((room - x - 8) / 33).toInt().coerceAtLeast(0)); val more = places - fit; val each = ((room - 8) / 33).toInt().coerceAtLeast(1)
    return rows.mapIndexed { i, r -> if (i == rows.lastIndex) Board(r, plate, fit) else Board(r) } + if (more > 0) listOf(Board(emptyList(), null, minOf(each, more))) else emptyList()
}

/** How wide the inside of a case is, for a case [wide] dp wide: its sides, and the air beside the books. */
const val CASE_SIDES = 34f

/** The case itself: walnut sides, dark inside. */
@Composable
fun Case(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.fillMaxWidth().dropShadow(RectangleShape, BoxShadow(radius = 26.dp, color = Color.Black, offset = DpOffset(0.dp, 16.dp), alpha = .6f)).drawWithCache {
        val d = 1.dp.toPx(); val shape = box(size, 10 * d, 10 * d, 4 * d, 4 * d)
        val wood = Brush.horizontalGradient(0f to Color(0xFF5B3A26), 5 * d / size.width to Color(0xFF7A5136), 11 * d / size.width to Color(0xFF4A2F1F), .5f to Color(0xFF3A2518), 1 - 11 * d / size.width to Color(0xFF4A2F1F), 1 - 5 * d / size.width to Color(0xFF7A5136), 1f to Color(0xFF4D3120))
        val lines = Brush.linearGradient(0f to Color(0x33000000), 1 / 11f to Color(0x33000000), 1.01f / 11 to Color.Transparent, 4 / 11f to Color.Transparent, 4.01f / 11 to Color(0x0CFFBE82), 6 / 11f to Color(0x0CFFBE82), 6.01f / 11 to Color.Transparent, start = Offset.Zero, end = Offset(11 * d, .19f * d), tileMode = TileMode.Repeated)
        onDrawBehind {
            drawPath(box(size, 10 * d, 10 * d, 4 * d, 4 * d, grow = d), Color.Black); drawPath(shape, wood); drawPath(shape, lines); drawPath(shape, grain)
            drawLine(Color(0x59FFD6AA), Offset(12 * d, .5f * d), Offset(size.width - 12 * d, .5f * d), d)
            drawRect(Color.Black, Offset(10 * d, 11 * d), Size(size.width - 20 * d, size.height - 11 * d))
        }
    }.padding(start = 11.dp, end = 11.dp, top = 12.dp), content = content,
)

/** A board's ground, its lamp and its metal edge; [k] scales everything, [high] is the room for books in dp before that. */
private fun CacheDrawScope.boardGround(k: Float, high: Float): DrawScope.() -> Unit {
    val d = density * k; val inside = size.height - 24 * d; val w = size.width; val plank = 54 * d; val back = Path().apply { addRect(Rect(0f, 0f, w, inside)) }
    val warm = oval(back, w / 2, 0f, w * .7f, inside * .6f, 0f to Color(0x2BFFD6A0), .78f to Color.Transparent)
    val sides = Brush.horizontalGradient(0f to Color(0x99000000), .09f to Color.Transparent, .91f to Color.Transparent, 1f to Color(0x99000000)); val roof = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, endY = 18 * d)
    val metal = Brush.verticalGradient(0f to Color(0xFF5D616E), .16f to Color(0xFF363944), 1f to Color(0xFF23252D), startY = inside, endY = size.height); val lip = Path().apply { addRect(Rect(0f, inside, w, size.height)) }
    val lamp = Brush.verticalGradient(0f to Color(0x59FFCD8C), 1f to Color.Transparent, endY = 13 * d)
    return {
        drawRect(Color(0xFF1C1713), size = Size(w, inside)); var x = plank; while (x < w) { drawRect(Color(0xFF15110E), Offset(x - d, 0f), Size(d, inside)); x += plank }
        warm(); drawRect(sides, size = Size(w, inside)); drawRect(roof, size = Size(w, inside))
        drawRect(lamp, Offset(w * .2f, 0f), Size(w * .6f, 13 * d), alpha = .55f); drawRect(Color(0xFFFFE2B4), Offset(w * .2f, 0f), Size(w * .6f, 1.5f * d), alpha = .75f)
        drawPath(lip, metal); drawPath(lip, grain); drawRect(Color(0x66FFFFFF), Offset(0f, inside), Size(w, d))
    }
}

private fun DrawScope.bookend(at: Offset, s: Size) {
    val d = 1.dp.toPx(); val shape = box(s, 2 * d, minOf(9 * d, s.width * .7f), 0f, 0f, at = at)
    drawPath(box(s, 2 * d, minOf(9 * d, s.width * .7f), 0f, 0f, at = Offset(at.x + 3 * d, at.y + d)), Color(0x73000000)); drawPath(shape, Brush.verticalGradient(listOf(Color(0xFF8D919E), Color(0xFF3A3D48)), at.y, at.y + s.height))
    drawPath(shape, Brush.horizontalGradient(0f to Color(0x59FFFFFF), .3f to Color.Transparent, startX = at.x, endX = at.x + s.width))
}

@Composable
private fun BoxScope.Plate(plate: Pair<String, String>?, k: Float, onPlate: (() -> Unit)?) = plate?.let { (bold, quiet) ->
    Row(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().then(if (onPlate != null) Modifier.opens("Open the shelf of $bold", onClick = onPlate) else Modifier).height((24 * k).dp),
        Arrangement.spacedBy((11 * k).dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Steady(1f) {
            val st = type.tiny.copy(fontSize = (11.5f * k).sp, lineHeight = (15 * k).sp, shadow = stamped())
            if (bold.isNotEmpty()) Txt(bold, style = st.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
            Txt(quiet, style = st, color = Color(0xFFB9BDCA), maxLines = 1)
            if (onPlate != null) Icon(Icons.fwd, Color(0xFFB9BDCA), size = 13.dp)
        }
    }
}

/** One board up close: every book can be pulled out. [k] zooms all of it. [arrives] = the book that slides in when it is first seen. */
@Composable
fun Shelf(b: Board, k: Float = 1f, arrives: String? = null, onBook: (Bound) -> Unit) = Box(Modifier.fillMaxWidth().height((206 * k).dp).drawWithCache { val g = boardGround(k, 182f); onDrawBehind { g() } }) {
    Row(Modifier.fillMaxSize().padding(start = (6 * k).dp, end = (6 * k).dp, bottom = (24 * k).dp).clipToBounds(), Arrangement.spacedBy((1 * k).dp), Alignment.Bottom) {
        b.books.forEach { x -> key(x.id) { Spine(x, k, x.id == arrives) { onBook(x) } } }
        repeat(b.places) {
            Spacer(Modifier.size((32 * k).dp, (140 * k).dp).drawBehind {
                val d = 1.dp.toPx(); val shape = box(size, 3 * d, 3 * d, 0f, 0f, grow = -.75f * d); drawPath(shape, Color(0x0CFFD6A0))
                drawPath(Path().apply { moveTo(d, size.height); lineTo(d, 4 * d); quadraticTo(d, d, 4 * d, d); lineTo(size.width - 4 * d, d); quadraticTo(size.width - d, d, size.width - d, 4 * d); lineTo(size.width - d, size.height) }, Color(0x61FFE2B4), style = Stroke(1.5f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4 * d, 3 * d))))
            })
        }
        if (b.books.isNotEmpty() && b.places == 0) Spacer(Modifier.size((13 * k).dp, (62 * k).dp).drawBehind { bookend(Offset.Zero, size) })
    }
    Plate(b.plate, k, null)
}

@Composable
private fun Spine(b: Bound, k: Float, arrives: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }; val press = pressed(source); val over by source.collectIsHoveredAsState()
    val style = print(12.5f * k, b.cloth); val measure = rememberTextMeasurer()
    val lift by animateFloatAsState(if (over) 7f else 0f, tween(220, easing = OVERSHOOT), label = "spine")
    // A finished book comes in from above, turned to its spine, and settles between the others.
    val land = remember { Animatable(if (arrives) 1f else 0f) }
    LaunchedEffect(Unit) { if (arrives) { delay(350); land.animateTo(0f, spring(.62f, 130f)) } }
    Spacer(
        Modifier.size((b.thick * k).dp, (b.tall * k).dp).graphicsLayer {
            translationY = -(lift + 14 * press.value + 190 * land.value) * density * k; rotationZ = -5f * land.value; alpha = (1.4f - land.value).coerceIn(0f, 1f); transformOrigin = TransformOrigin(0f, 1f)
        }.focusRing(keyFocus(source), 3.dp).combinedClickable(source, indication = null, role = Role.Button, onClick = onClick).hoverable(source)
            .semantics { contentDescription = b.title }
            .drawWithCache {
                val words = spineWords(measure, b.title, style, b.thick, size.height - 38 * density * k) { it.fontSize.toPx() }
                onDrawBehind { spine(b, Offset.Zero, size, false); words(words, Offset(0f, 0f), size) }
            },
    )
}

/**
 * A board of a whole wall of books, drawn as one picture. Sliding over the spines tells [onOver] which book it is,
 * touching one opens it with [onBook].
 */
@Composable
fun SmallShelf(b: Board, scale: Float, over: String?, onPlate: (() -> Unit)?, onOver: (Bound?) -> Unit, onBook: (Bound) -> Unit) {
    val high = (168 * scale + 10).roundToInt() + 24; val now by rememberUpdatedState(b); val open by rememberUpdatedState(onBook)
    fun at(x: Float, width: Float): Bound? { var l = 6f; now.books.forEach { val w = it.thick * scale; if (x * width < l + w + .5f) return it.takeIf { _ -> x * width >= l - 4 }; l += w + 1 }; return null }
    Box(Modifier.fillMaxWidth().height(high.dp)) {
        var wide by remember { mutableFloatStateOf(1f) }
        Spacer(
            Modifier.fillMaxSize().onSizeChanged { wide = it.width.toFloat() }.semantics { contentDescription = b.books.joinToString { it.title } }
                .composed { val d = LocalDensity.current.density; reads { o -> onOver(o?.let { at(it.x, wide / d) }) }.pointerInput(Unit) { detectTapGestures { p -> at(p.x / size.width, size.width / density)?.let { open(it) } } } }
                .drawWithCache {
                    val g = boardGround(1f, high - 24f); val d = density
                    onDrawBehind {
                        g(); var x = 6 * d; val floor = size.height - 24 * d
                        b.books.forEach { z -> val s = Size(z.thick * scale * d, z.tall * scale * d); val up = if (z.id == over) 12 * d else 0f; if (up == 0f) spine(z, Offset(x, floor - s.height), s, true); x += s.width + d }
                        if (b.books.isNotEmpty() && size.width - x > 34 * d) bookend(Offset(x + d, floor - 28 * d), Size(7 * d, 28 * d))
                        x = 6 * d; b.books.forEach { z -> val s = Size(z.thick * scale * d, z.tall * scale * d); if (z.id == over) spine(z, Offset(x, floor - s.height - 12 * d), s, true, out = true); x += s.width + d }
                    }
                },
        )
        Plate(b.plate, 1f, onPlate)
    }
}

/** The books that wait, lying on top of each other. */
@Composable
fun Pile(books: List<Bound>, modifier: Modifier = Modifier, onBook: (Bound) -> Unit) = Column(modifier.fillMaxWidth().padding(bottom = 11.dp).drawBehind {
    val d = 1.dp.toPx(); val s = Size(size.width, 11 * d); val at = Offset(0f, size.height)
    for (k in 1..3) drawRect(Color(0x40000000), Offset(0f, at.y + 11 * d), Size(size.width, k * 3 * d))
    drawPath(box(s, 2 * d, at = at), Brush.verticalGradient(0f to Color(0xFF5D616E), .2f to Color(0xFF363944), 1f to Color(0xFF23252D), startY = at.y, endY = at.y + s.height)); drawRect(Color(0x4DFFFFFF), at, Size(size.width, d))
}, Arrangement.spacedBy(1.dp)) {
    books.forEachIndexed { i, b ->
        val source = remember { MutableInteractionSource() }; val style = print(13f, b.cloth)
        BoxWithConstraints(Modifier.fillMaxWidth().padding(start = listOf(14, 34, 6, 22)[i % 4].dp)) {
            Box(
                Modifier.width(minOf(maxWidth, (230 + b.pages % 5 * 14).dp)).height((b.pages / 11f).coerceIn(44f, 54f).dp).sinks(pressed(source), .985f).focusRing(keyFocus(source), 3.dp)
                    .combinedClickable(source, indication = null, role = Role.Button) { onBook(b) }.semantics { contentDescription = b.title }
                    .drawWithCache {
                        val d = 1.dp.toPx(); val shape = box(size, 2 * d); val light = Brush.verticalGradient(0f to Color(0x33FFFFFF), .4f to Color.Transparent, 1f to Color(0x80000000))
                        onDrawBehind {
                            drawPath(box(size, 2 * d, grow = .5f * d), Color.Black); drawPath(shape, b.cloth.color); drawPath(shape, grain); drawPath(shape, light)
                            drawRect(FOIL, Offset(9 * d, 0f), Size(1.5f * d, size.height)); drawRect(FOIL, Offset(size.width - 12 * d, 0f), Size(1.5f * d, size.height))
                        }
                    }.padding(horizontal = 22.dp),
                Alignment.CenterStart,
            ) { Steady(1.15f) { Txt(b.title, style = style, maxLines = 1) } }
        }
    }
}

/** The cloths to bind a new book in. */
@Composable
fun ClothKeys(chosen: Cloth, onChoose: (Cloth) -> Unit) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp), Arrangement.spacedBy(9.dp)) {
    Cloth.entries.forEach { c ->
        val source = remember { MutableInteractionSource() }
        Spacer(
            Modifier.size(44.dp).sinks(pressed(source)).focusRing(keyFocus(source), 9.dp).combinedClickable(source, indication = null, role = Role.RadioButton) { onChoose(c) }
                .semantics { contentDescription = c.key.sentence(); selected = c == chosen }
                .drawWithCache {
                    val d = 1.dp.toPx(); val shape = box(size, 9 * d); val sheen = fade(115f, size, 0f to Color(0x24FFFFFF), .5f to Color.Transparent)
                    onDrawBehind {
                        soft(size, 9 * d, false, Offset(0f, 3 * d), 5 * d, Color.Black.copy(alpha = .8f)); drawPath(box(size, 9 * d, grow = d), Color.Black); drawPath(shape, c.color); drawPath(shape, grain); drawPath(shape, sheen)
                        if (c == chosen) drawPath(box(size, 9 * d, grow = 3 * d), Look.lit, style = Stroke(2 * d))
                    }
                },
        )
    }
}
