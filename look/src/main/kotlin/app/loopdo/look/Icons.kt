package app.loopdo.look

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

private fun line(name: String, vararg d: String): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
    d.forEach { addPath(addPathNodes(it), stroke = SolidColor(Color.White), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }
}.build()

/** The app's own line icons, one stroke width. */
object Icons {
    val today by lazy { line("today", circle(12f, 12f, 8.5f), "m8.5 12.3 2.4 2.4 4.8-5.2") }
    val tasks by lazy { line("tasks", "M9 6.5h11M9 12h11M9 17.5h11", "M4.5 6.5h.01M4.5 12h.01M4.5 17.5h.01") }
    val habits by lazy { line("habits", "M17 3.5 20.5 7 17 10.5", "M20 7H8a4 4 0 0 0-4 4v1M7 20.5 3.5 17 7 13.5", "M4 17h12a4 4 0 0 0 4-4v-1") }
    val journal by lazy { line("journal", "M5 19.5 6 15 16 5a2.1 2.1 0 0 1 3 3L9 18z") }
    val stats by lazy { line("stats", "M5 20v-7M12 20V4M19 20v-11") }
    val gear by lazy { line("gear", circle(12f, 12f, 3f), "M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6l2.1 2.1M16.3 16.3l2.1 2.1M5.6 18.4l2.1-2.1M16.3 7.7l2.1-2.1") }
    val plus by lazy { line("plus", "M12 5v14M5 12h14") }
    val minus by lazy { line("minus", "M5 12h14") }
    val x by lazy { line("x", "m6.5 6.5 11 11M17.5 6.5l-11 11") }
    val back by lazy { line("back", "m14.5 5-7 7 7 7") }
    val fwd by lazy { line("fwd", "m9.5 5 7 7-7 7") }
    val photo by lazy { line("photo", "M6 6h12a2.5 2.5 0 0 1 2.5 2.5v8a2.5 2.5 0 0 1-2.5 2.5H6a2.5 2.5 0 0 1-2.5-2.5v-8A2.5 2.5 0 0 1 6 6z", circle(12f, 12.5f, 3.2f)) }
    val power by lazy { line("power", "M12 3.5v8", "M7 6.7a8 8 0 1 0 10 0") }
    val moon by lazy { line("moon", "M19.5 14.5A8 8 0 0 1 9.5 4.5a8 8 0 1 0 10 10z") }
    val sun by lazy { line("sun", circle(12f, 12f, 4f), "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M5.6 18.4 7 17M17 7l1.4-1.4") }
    val scale by lazy { line("scale", "M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4z", "M8 11a5.5 5.5 0 0 1 8 0l-2.5 2.5h-3z") }
    val link by lazy { line("link", "M9.5 14.5l5-5M8 11l-2 2a3.5 3.5 0 0 0 5 5l2-2M16 13l2-2a3.5 3.5 0 0 0-5-5l-2 2") }
    val repeat get() = habits
    val drop by lazy { line("drop", "M12 3.5s6 6.6 6 11a6 6 0 0 1-12 0c0-4.4 6-11 6-11z") }
    val glass by lazy { line("glass", "M6 4h12l-1.6 16H7.6z", "M6.9 12h10.2") }
    val bottle by lazy { line("bottle", "M10 3h4v3.5l2 3V20a1 1 0 0 1-1 1H9a1 1 0 0 1-1-1V9.5l2-3z", "M8 13h8") }
    val mug by lazy { line("mug", "M5 6h11v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2zM16 9h2.5a1.5 1.5 0 0 1 1.5 1.5v3a1.5 1.5 0 0 1-1.5 1.5H16") }
    val food by lazy { line("food", "M7 3v7a2 2 0 0 0 4 0V3M9 12v9M16.5 3c-2 1.5-2.5 4-2.5 7h2.5zM16.5 10v11") }
    val library by lazy { line("library", "M5 4h4v16H5zM9 4h4v16H9zM14.2 5.2l3.8-1 3.4 15-3.8 1z") }
    val money by lazy { line("money", "M6 3h12v18l-2.4-1.6L13.2 21 12 20.2 10.8 21l-2.4-1.6L6 21z", "M9 8h6M9 12h6") }
    val goals by lazy { line("goals", circle(6f, 6f, 2.5f), circle(18f, 18f, 2.5f), "M6 8.5c0 8 12 1 12 7") }
    /** A cup's picture: by its name, else by how much it holds. */
    fun cup(name: String, ml: Int) = when {
        name.contains("mug", true) || name.contains("cup", true) || name.contains("tea", true) || name.contains("coffee", true) -> mug
        name.contains("bottle", true) || name.contains("flask", true) || ml >= 500 -> bottle
        else -> glass
    }
    private val mouths = listOf("M8 16.5q4-4 8 0", "M8.5 15.8q3.5-2 7 0", "M8.5 15.2h7", "M8.5 14.6q3.5 2.4 7 0", "M7.8 13.8q4.2 5 8.4 0")
    private val faces by lazy { mouths.mapIndexed { i, m -> line("mood${i + 1}", circle(12f, 12f, 9f), "M9 9.8v.01M15 9.8v.01", m) } }
    /** 1 awful … 5 great. */
    fun face(mood: Int): ImageVector = faces[(mood - 1).coerceIn(0, 4)]
}

val MOOD_WORDS = listOf("Awful", "Low", "Okay", "Good", "Great")

@Composable
fun Icon(icon: ImageVector, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp, label: String? = null) =
    Image(icon, label, modifier.size(size), colorFilter = ColorFilter.tint(color))
