package app.loopdo.look

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs

/**
 * The corners of the whole app (owner: "the G2 curve for nearly everything"). A round corner jumps from straight to
 * curved; these ease in. Pills are |x|^2.27 + |y|^2.27 = 1, everything else |x|^3.03 + |y|^3.03 = 1, each drawn as two
 * Bézier curves per corner ([m] = the point on the diagonal, [a] and [b] = their handles, fitted to within 0.4 %).
 */
private enum class Bend(val m: Float, val a: Float, val b: Float) { PILL(.73644f, .387f, .138f), SOFT(.7956f, .56313f, .10708f) }

/**
 * A box with G2 corners at [at]. [r] is the plain radius it stands for; radii under 3 px stay round, and a box that is
 * nothing but its radius is a true circle (unless it is a [pill]). [grow] moves the whole edge out (or in).
 */
internal fun Density.box(size: Size, r: Float, pill: Boolean = false, grow: Float = 0f, at: Offset = Offset.Zero): Path = box(size, r, r, r, r, pill, grow, at)

internal fun Density.box(size: Size, tl: Float, tr: Float, br: Float, bl: Float, pill: Boolean = false, grow: Float = 0f, at: Offset = Offset.Zero): Path = Path().apply {
    val e = Rect(at.x - grow, at.y - grow, at.x + size.width + grow, at.y + size.height + grow)
    if (e.width <= 0f || e.height <= 0f) return@apply
    if (!pill && tl == br && abs(size.width - size.height) < 1f && tl * 2 >= size.width - 1f) { addOval(e); return@apply }
    val small = 3.dpx(this@box)
    fun rx(r: Float) = if (r <= 0f) 0f else (if (r < small) r else minOf(r * if (pill) 1.2f else 1.42f, size.width / 2)) .plus(grow).coerceIn(0f, e.width / 2)
    fun ry(r: Float) = if (r <= 0f) 0f else (if (r < small) r else minOf(if (pill) r else r * 1.42f, size.height / 2)).plus(grow).coerceIn(0f, e.height / 2)
    val k = if (pill) Bend.PILL else Bend.SOFT
    /** One corner: [p] maps the unit curve (0,1) → (1,0) onto the page. */
    fun turn(p: (Float, Float) -> Offset) {
        fun to(a: Offset, b: Offset, c: Offset) = cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        to(p(k.a, 1f), p(k.m - k.b, k.m + k.b), p(k.m, k.m)); to(p(k.m + k.b, k.m - k.b), p(1f, k.a), p(1f, 0f))
    }
    moveTo(e.left + rx(tl), e.top)
    lineTo(e.right - rx(tr), e.top); if (tr > 0f) turn { x, y -> Offset(e.right - rx(tr) * (1 - x), e.top + ry(tr) * (1 - y)) }
    lineTo(e.right, e.bottom - ry(br)); if (br > 0f) turn { x, y -> Offset(e.right - rx(br) * (1 - y), e.bottom - ry(br) * (1 - x)) }
    lineTo(e.left + rx(bl), e.bottom); if (bl > 0f) turn { x, y -> Offset(e.left + rx(bl) * (1 - x), e.bottom - ry(bl) * (1 - y)) }
    lineTo(e.left, e.top + ry(tl)); if (tl > 0f) turn { x, y -> Offset(e.left + rx(tl) * (1 - y), e.top + ry(tl) * (1 - x)) }
    close()
}

private fun Int.dpx(d: Density) = this * d.density

/** The same corners as a shape, for cutting pictures and for shadows. */
class Soft(private val radius: Dp, private val pill: Boolean = false) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Generic(density.box(size, radius.value * density.density, pill))
    override fun equals(other: Any?) = other is Soft && other.radius == radius && other.pill == pill
    override fun hashCode() = radius.hashCode() * 31 + pill.hashCode()
}
