package app.loopdo.desktop.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.Density
import app.loopdo.look.LocalDesk
import app.loopdo.look.LookTheme
import app.loopdo.look.SheetHost

private fun fontBytes(name: String): ByteArray = UiZoom::class.java.getResourceAsStream("/font/$name")!!.use { it.readBytes() }

/** JetBrains Mono (OFL), as on the phone. */
val Mono: FontFamily by lazy {
    FontFamily(
        Font("jbm-regular", fontBytes("jetbrains_mono_regular.ttf"), FontWeight.Normal),
        Font("jbm-semibold", fontBytes("jetbrains_mono_semibold.ttf"), FontWeight.SemiBold),
        Font("jbm-bold", fontBytes("jetbrains_mono_bold.ttf"), FontWeight.Bold),
        Font("jbm-extrabold", fontBytes("jetbrains_mono_extrabold.ttf"), FontWeight.ExtraBold),
    )
}

/** Shippori Mincho (OFL): book covers and spines only. */
val BookSerif: FontFamily by lazy { FontFamily(Font("shippori-bold", fontBytes("shippori_mincho_bold.ttf"), FontWeight.Bold)) }

/** The shared look as a desk app. [zoom] scales everything drawn inside (the app's zoom, see [UiZoom]; 1 in tests and renders). */
@Composable
fun LoopDoTheme(zoom: Float = 1f, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDesk provides true, LocalDensity provides Density(d.density * zoom, d.fontScale)) {
        LookTheme(Mono, BookSerif) { SheetHost { content() } }
    }
}
