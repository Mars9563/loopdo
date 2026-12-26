package app.loopdo.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Someone, as the first letter of their name on a round lamp. The name always stands beside it. */
@Composable
fun Face(name: String, hue: Hue, size: Dp = 36.dp) = Box(
    Modifier.size(size).clearAndSetSemantics {}.drawBehind {
        val d = 1.dp.toPx(); val r = this.size.minDimension / 2
        drawCircle(Color(0x80000000), r + d, center + Offset(0f, 2 * d)); drawCircle(Color.Black, r + d)
        drawCircle(Brush.verticalGradient(listOf(hue.from, hue.to)), r)
        drawCircle(Brush.radialGradient(listOf(Color(0x99FFFFFF), Color.Transparent), Offset(this.size.width * .35f, this.size.height * .25f), r * 1.2f), r)
        drawCircle(Brush.verticalGradient(0f to Color(0x80FFFFFF), .3f to Color.Transparent), r - d / 2, style = Stroke(d))
    },
    Alignment.Center,
) {
    // One sign as people see it, also when it is an emoji or a kanji.
    val it = java.text.BreakIterator.getCharacterInstance().run { setText(name); if (name.isEmpty()) "" else name.substring(0, next()) }
    Steady { Txt(it.uppercase(), style = (if (size < 30.dp) type.tiny else type.small).copy(fontWeight = FontWeight.ExtraBold), color = Color(0xFF101116), align = TextAlign.Center, maxLines = 1) }
}
