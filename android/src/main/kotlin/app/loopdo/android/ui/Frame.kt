package app.loopdo.android.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.layout.PaddingValues
import app.loopdo.look.Hue
import app.loopdo.look.LocalAccent
import app.loopdo.look.pale
import app.loopdo.look.accent
import app.loopdo.look.Steady
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.loopdo.look.AddKey
import app.loopdo.look.Icon
import app.loopdo.look.Icons
import app.loopdo.look.Look
import app.loopdo.look.RoundKey
import app.loopdo.look.Tell
import app.loopdo.look.Txt
import app.loopdo.look.glow
import app.loopdo.look.plate
import app.loopdo.look.pocket
import app.loopdo.look.sentence
import app.loopdo.look.type
import kotlinx.coroutines.delay

enum class Tab(val label: String, val icon: ImageVector, val hue: Hue = Hue.ICE) {
    TODAY("Today", Icons.today), TASKS("Tasks", Icons.tasks, Hue.GREEN), HABITS("Habits", Icons.habits, Hue.CYAN), JOURNAL("Journal", Icons.journal), STATS("Stats", Icons.stats, Hue.MAGENTA)
}

/** The light of the page that is open, for the lamp over its tab; null = the tab's own. */
private class PageLight { var hue by mutableStateOf<Hue?>(null) }
private val LocalPageLight = staticCompositionLocalOf<PageLight?> { null }

/** A page in a light of its own: its keys, and the lamp over the tab. */
@Composable
fun Lit(hue: Hue, page: @Composable () -> Unit) {
    val light = LocalPageLight.current
    DisposableEffect(hue) { light?.hue = hue; onDispose { if (light?.hue == hue) light.hue = null } }
    CompositionLocalProvider(LocalAccent provides hue, content = page)
}

/** What opens over a page (a form), in the light of that page. */
@Composable
fun InPageLight(content: @Composable () -> Unit) = CompositionLocalProvider(LocalAccent provides (LocalPageLight.current?.hue ?: LocalAccent.current), content = content)

/** The page above, the five tabs below. The keyboard covers the tabs, and the page shrinks to stay above whichever is taller. */
@Composable
fun Shell(tab: Tab, onTab: (Tab) -> Unit, page: @Composable () -> Unit) {
    val lamp = remember { PageLight() }
    CompositionLocalProvider(LocalPageLight provides lamp, LocalAccent provides tab.hue) { ShellFrame(tab, lamp.hue ?: tab.hue, onTab, page) }
}

@Composable
private fun ShellFrame(tab: Tab, hue: Hue, onTab: (Tab) -> Unit, page: @Composable () -> Unit) {
    val height = 46.dp + with(LocalDensity.current) { 17.sp.toDp() }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.add(WindowInsets(bottom = height)).union(WindowInsets.ime))) { page() }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().plate().navigationBarsPadding().height(height).padding(horizontal = 6.dp)) {
            Tab.entries.forEach { t ->
                val on = t == tab
                val light = hue.from
                val color = if (on) Look.lit else Look.dim
                Column(
                    Modifier.weight(1f).fillMaxSize().clipToBounds().drawBehind {
                        // The lamp over the tab you are on.
                        val w = 26.dp.toPx(); val h = 3.dp.toPx(); val x = (size.width - w) / 2
                        if (on) drawCircle(Brush.radialGradient(listOf(light.copy(alpha = .42f), light.copy(alpha = 0f)), Offset(size.width / 2, 0f), 20.dp.toPx()), 20.dp.toPx(), Offset(size.width / 2, 0f))
                        drawRoundRect(if (on) light else Look.slot, Offset(x, 0f), Size(w, h), CornerRadius(1.5.dp.toPx()))
                    }
                        .combinedClickable(remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = { onTab(t) })
                        .semantics { selected = on },
                    Arrangement.spacedBy(2.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, if (on) light.pale(.3f) else color)
                    Steady { Txt(t.label, style = type.tiny.copy(fontSize = 11.sp, lineHeight = 14.sp, shadow = if (on) glow(1f, light) else null), color = color, align = TextAlign.Center, maxLines = 1) }
                }
            }
        }
    }
}

/** A short message at the foot of a page, perhaps with Undo; it leaves by itself. */
class Say(val text: String, val id: Long, val bad: Boolean = false, val undo: (() -> Unit)? = null, val onGone: () -> Unit)

/** Counts a message down: longer when there is something to undo or it says what went wrong. */
@Composable
fun Fades(say: Say?) = LaunchedEffect(say?.id) { say?.let { delay(if (it.undo != null || it.bad) 5_000 else 3_000); it.onGone() } }

/**
 * One page: a [header] plate, the sunken body that scrolls, perhaps a [foot] plate (a writer) and the round add key.
 * [onBack] also answers the back gesture; [edge] = the body reaches the sides (a graph).
 */
@Composable
fun Page(
    header: @Composable ColumnScope.() -> Unit, onBack: (() -> Unit)? = null, foot: (@Composable () -> Unit)? = null, add: String? = null, onAdd: () -> Unit = {},
    say: Say? = null, scroll: ScrollState? = rememberScrollState(), modifier: Modifier = Modifier, edge: Boolean = false, body: @Composable ColumnScope.() -> Unit,
) {
    if (onBack != null) BackHandler(onBack = onBack)
    Fades(say)
    Column(modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().plate(0.dp, Look.plate0, Look.plate0, light = false).statusBarsPadding(), content = header)
        Box(Modifier.weight(1f).fillMaxWidth().pocket().clipToBounds()) {
            Column(
                (if (scroll != null) Modifier.fillMaxSize().verticalScroll(scroll) else Modifier.fillMaxSize())
                    .padding(if (edge) PaddingValues(0.dp) else PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = if (scroll == null) 0.dp else if (add != null) 96.dp else 26.dp)),
                content = body,
            )
            val up by animateDpAsState(if (say != null) 66.dp else 0.dp, label = "add key")
            if (add != null) AddKey(add, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 18.dp + up), onAdd)
            say?.let { s -> Tell(if (s.undo == null) s.text.sentence() else s.text, Modifier.align(Alignment.BottomCenter).padding(13.dp), s.bad, s.undo?.let { "Undo" }) { s.undo?.invoke() } }
        }
        foot?.let { Box(Modifier.fillMaxWidth().plate().padding(horizontal = 13.dp, vertical = 11.dp)) { it() } }
    }
}

/** The usual header: back, a title with a quiet line under it, and what belongs at the right; [under] = a row of its own below. */
@Composable
fun ColumnScope.Heading(
    title: String, sub: String? = null, hot: Boolean = false, onBack: (() -> Unit)? = null, right: @Composable RowScope.() -> Unit = {},
    under: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 66.dp).padding(start = if (onBack != null) 12.dp else 18.dp, end = 16.dp, top = 6.dp, bottom = 10.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        onBack?.let { RoundKey(Icons.back, "Back", onClick = it) }
        Column(Modifier.weight(1f)) {
            Txt(title, Modifier.semantics { heading() }, type.title, maxLines = 2)
            sub?.let { Txt(it, style = type.meta, color = if (hot) Look.hot else Look.dim) }
        }
        right()
    }
    under?.let { Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) { it() } }
}

/** A whole-screen plate without tabs: sign-in, setup, the lock. [center] = its few words sit in the middle. */
@Composable
fun Bare(center: Boolean = false, onBack: (() -> Unit)? = null, body: @Composable ColumnScope.() -> Unit) {
    if (onBack != null) BackHandler(onBack = onBack)
    Column(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).verticalScroll(rememberScrollState())
            .statusBarsPadding().padding(horizontal = 22.dp, vertical = if (onBack != null) 14.dp else 44.dp),
        if (center) Arrangement.Center else Arrangement.Top,
    ) {
        onBack?.let { RoundKey(Icons.back, "Back", onClick = it); Spacer(Modifier.size(20.dp)) }
        body()
    }
}

/** The app's name, stamped on a bare plate. */
@Composable
fun Mark(modifier: Modifier = Modifier) = Txt("loopdo_", modifier.padding(bottom = 6.dp), type.mark)

@Composable
fun Gap(height: Dp) = Spacer(Modifier.height(height))
