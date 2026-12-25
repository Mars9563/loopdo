package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Kind
import app.loopdo.look.LocalAccent
import app.loopdo.screens.life.LifePage
import app.loopdo.screens.life.LifeScope
import app.loopdo.screens.life.LifeSheets
import app.loopdo.screens.life.page
import app.loopdo.shared.life.Tracker

/** Water, Sleep, Food, Library or Money: its blocks side by side. */
@Composable
fun LifePane(scope: LifeScope, tracker: Tracker) {
    val p: LifePage = scope.page(tracker)
    CompositionLocalProvider(LocalAccent provides p.hue) {
        Page({ PageTop(p.title, p.sub) { p.right.forEach { k -> Key(k.label, kind = if (k.pale) Kind.PALE else Kind.CAP, icon = if (k.pale) Icons.plus else null) { scope.state.open(k.sheet) } } } }) {
            p.columns.forEachIndexed { i, c ->
                // The library's desk keeps its width, so the bookcase gets all the room there is.
                val body: @Composable ColumnScope.() -> Unit = { c() }
                if (tracker == Tracker.READING && i == 0) PocketBox(Modifier.width(384.dp).fillMaxHeight(), content = body) else Pocket(p.shares[i], content = body)
            }
        }
        scope.LifeSheets()
    }
}
