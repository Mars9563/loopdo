package app.loopdo.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import app.loopdo.client.today.DayLine
import app.loopdo.look.DayLight
import app.loopdo.look.Glow
import app.loopdo.look.Hue

/** Today as light, for both devices. [onRead] gets the words of what is under the finger, null when nothing is. */
@Composable
fun DayGraph(line: DayLine?, left: String, modifier: Modifier = Modifier, height: Dp, onRead: (String?) -> Unit) {
    val things = remember(line?.marks) { line?.marks.orEmpty().mapIndexed { i, m -> Glow(m.id.ifEmpty { "$i" }, m.at, m.strength, Hue.of(m.color), m.words) } }
    DayLight(things, line?.usual.orEmpty(), line?.now ?: 0f, line?.hours.orEmpty(), "Your day so far: ${count(things.size, "thing")} done, $left", modifier, height) { onRead(it?.words) }
}
