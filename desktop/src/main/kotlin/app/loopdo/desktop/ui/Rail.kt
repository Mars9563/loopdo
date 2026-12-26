package app.loopdo.desktop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import app.loopdo.client.journal.JournalModel
import app.loopdo.client.journal.LogItem
import app.loopdo.client.life.LifeUi
import app.loopdo.client.life.hours
import app.loopdo.client.life.num
import app.loopdo.client.tasks.TasksPage
import app.loopdo.client.today.TodayModel
import app.loopdo.client.today.countdown
import app.loopdo.desktop.VERSION
import app.loopdo.look.Icon
import app.loopdo.look.Look
import app.loopdo.look.Txt
import app.loopdo.look.cap
import app.loopdo.look.focusRing
import app.loopdo.look.keyFocus
import app.loopdo.look.litWell
import app.loopdo.look.pale
import app.loopdo.look.plate
import app.loopdo.look.pressed
import app.loopdo.look.sinks
import app.loopdo.look.type
import app.loopdo.screens.count
import app.loopdo.screens.life.standing
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.stats.isoWeek
import kotlinx.coroutines.delay
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.math.abs

/** The slim rail: the logo, a key per place with only its icon, and the sync light. What a key is stands in a small plate beside it. */
@Composable
internal fun Rail(place: Place, onPlace: (Place) -> Unit, places: List<Place>, saved: Saved, says: (Place) -> String?) = Column(
    Modifier.width(70.dp).fillMaxHeight().plate().padding(top = 14.dp, bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    val logo = remember { MutableInteractionSource() }
    Tipped(logo, "loopdo_", null) {
        Box(Modifier.size(42.dp).sinks(pressed(logo)).focusRing(keyFocus(logo), 12.dp).combinedClickable(logo, indication = null, role = Role.Button, onClick = { onPlace(Place.TODAY) }).semantics { contentDescription = "loopdo_" }) { Logo(42.dp) }
    }
    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 13.dp)) {
        // In a low window the keys move closer and get a little smaller before the rail has to scroll.
        val gaps = places.indices.filter { places[it].endsGroup(places.getOrNull(it + 1)) }.toSet()
        val slot = ((maxHeight - 11.dp * gaps.size) / places.size.coerceAtLeast(1)).coerceIn(40.dp, 54.dp); val key = minOf(46.dp, slot - 4.dp)
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            places.forEachIndexed { i, p -> Box(Modifier.fillMaxWidth().height(slot + if (i in gaps) 11.dp else 0.dp), Alignment.TopCenter) { RailKey(p, p == place, key, says(p)) { onPlace(p) } } }
        }
    }
    val sync = remember { MutableInteractionSource() }; val light = if (saved.ok) Look.green else Look.amber
    Tipped(sync, saved.text, saved.note) {
        Box(Modifier.size(46.dp, 34.dp).hoverable(sync).semantics { contentDescription = listOfNotNull(saved.text, saved.note).joinToString(", ") }.drawBehind {
            val d = 1.dp.toPx(); val r = 4.5f * d
            drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .5f), Color.Transparent), center, 15 * d), 15 * d)
            drawCircle(Color(0x24FFFFFF), r + 3 * d, center + Offset(0f, d)); drawCircle(Color.Black, r + 3 * d); drawCircle(light, r)
        })
    }
}

/** Room below it: its group ends here, also when the last of the group isn't tracked. */
private fun Place.endsGroup(next: Place?) = next != null && (last || tracker != null && next.tracker == null)

@Composable
private fun RailKey(p: Place, on: Boolean, size: Dp, says: String?, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(Modifier.fillMaxWidth().height(size).drawBehind {
        if (!on) return@drawBehind
        // The light at the window's edge.
        val d = 1.dp.toPx(); val h = 22 * d; val y = (this.size.height - h) / 2; val c = p.hue.from
        val at = Offset(0f, this.size.height / 2); drawCircle(Brush.radialGradient(listOf(c.copy(alpha = .34f), Color.Transparent), at, 21 * d), 21 * d, at)
        drawRoundRect(c, Offset(-2 * d, y), Size(5 * d, h), CornerRadius(2 * d))
    }, Alignment.Center) {
        Tipped(source, p.title, says) {
            Box(
                Modifier.size(size).then(if (on) Modifier.litWell(p.hue.from, 15.dp, pill = false) else Modifier.sinks(pressed(source)).cap(15.dp)).focusRing(keyFocus(source), 15.dp)
                    .combinedClickable(source, indication = null, role = Role.Tab, onClick = onClick).semantics { selected = on; contentDescription = p.title; says?.let { stateDescription = it } },
                Alignment.Center,
            ) { Icon(p.icon, if (on) p.hue.from.pale(.3f) else Look.dim, size = 21.dp) }
        }
    }
}

/** The mark on its tile, as it stands in the menu and on the phone. Brought to its exact size by averaging: the canvas skips pixels when it draws this small. */
@Composable
internal fun Logo(size: Dp) {
    val px = with(LocalDensity.current) { size.roundToPx() }
    val art = remember(px) {
        val full = Rail::class.java.getResourceAsStream("/logo.png")!!.use(ImageIO::read)
        val at = BufferedImage(px, px, BufferedImage.TYPE_INT_ARGB).apply { createGraphics().run { drawImage(full.getScaledInstance(px, px, java.awt.Image.SCALE_AREA_AVERAGING), 0, 0, null); dispose() } }
        BitmapPainter(at.toComposeImageBitmap())
    }
    Image(art, null, Modifier.size(size))
}
private object Rail

/** [content] with a small plate of glass at its right while the mouse or the keyboard is on it: [name], and how it stands. */
@Composable
private fun Tipped(source: MutableInteractionSource, name: String, says: String?, content: @Composable () -> Unit) = Box {
    content()
    val over by source.collectIsHoveredAsState(); val down by source.collectIsPressedAsState(); val asked = over && !down || keyFocus(source)
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(asked) { if (asked) delay(120); shown = asked }
    if (shown) Popup(BESIDE) {
        val come = remember { Animatable(0f) }; LaunchedEffect(Unit) { come.animateTo(1f, spring(dampingRatio = .7f, stiffness = 900f)) }
        Column(
            Modifier.graphicsLayer { alpha = come.value.coerceIn(0f, 1f); translationX = -6.dp.toPx() * (1 - come.value) }.padding(start = 6.dp, end = 14.dp, top = 4.dp, bottom = 14.dp).clearAndSetSemantics {}
                .drawBehind {
                    val d = 1.dp.toPx(); val m = size.height / 2
                    drawPath(Path().apply { moveTo(-6 * d, m); lineTo(d, m - 6 * d); lineTo(d, m + 6 * d); close() }, Color(0xFF2A2D37))
                }.cap(11.dp, Color(0xF52E313C), Color(0xF51A1C24), light = Color(0x33FFFFFF), tall = true).padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 9.dp),
            Arrangement.spacedBy(1.dp),
        ) {
            Txt(name, style = type.small.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1)
            says?.let { Txt(it, style = type.tiny, color = Color(0xFFA9B4CC), maxLines = 1) }
        }
    }
}

/** At the right of what it belongs to, level with its middle, and never outside the window. */
private val BESIDE = object : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
        val gap = anchorBounds.width / 5
        // The plate has room for its shadow below it and less above: its own middle is a little higher than the popup's.
        val middle = popupContentSize.height / 2 - (anchorBounds.width / 9)
        return IntOffset(anchorBounds.right + gap, (anchorBounds.center.y - middle).coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
    }
}

/** How each place stands now, in a few words; null = nothing to say yet. */
internal fun railSays(p: Place, today: TodayModel?, tasks: TasksPage?, journal: JournalModel?, ui: LifeUi?): String? = when (p) {
    Place.TODAY -> today?.let { "${it.endsIn.countdown()} left" }
    Place.HABITS -> today?.habits?.takeIf { it.isNotEmpty() }?.let { l -> "${l.count { it.count >= it.target }} of ${l.size} done" }
    Place.GOALS -> ui?.goals?.chains?.firstOrNull()?.now?.let { "${it.goal.title}, ${it.standing().replaceFirstChar(Char::lowercase)}" }
    Place.TASKS -> tasks?.let { "${it.open} open" }
    Place.JOURNAL -> journal?.let { j -> j.today.blocks.sumOf { b -> b.items.count { it is LogItem.Line } }.let { if (it == 0) "Nothing yet today" else "${count(it, "line")} today" } }
    Place.WATER -> ui?.life?.let { l -> "${l.water(l.drunk[l.today] ?: 0, liters = true)} of ${l.water(l.target(Tracker.WATER))}" }
    Place.SLEEP -> ui?.life?.let { l -> l.slept(l.today)?.let { "Last night: ${hours(it)}" } ?: "Last night isn't logged yet" }
    Place.FOOD -> ui?.life?.let { l -> "${num(l.kcal(l.today).toLong())} kcal so far" }
    Place.LIBRARY -> ui?.life?.let { l -> if (l.desk.isEmpty()) "No book open" else "${count(l.desk.size, "book")} open" }
    Place.MONEY -> ui?.life?.let { l -> "${l.cash(abs(l.left))} ${if (l.left >= 0) "left" else "over the limit"}" }
    Place.STATS -> today?.let { "Week ${isoWeek(it.date)}" }
    Place.SETTINGS -> "Version $VERSION"
}
