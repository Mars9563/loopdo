package app.loopdo.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.loopdo.desktop.ui.LoopDoTheme
import app.loopdo.desktop.ui.Place
import app.loopdo.desktop.ui.Saved
import app.loopdo.desktop.ui.Shell
import app.loopdo.desktop.ui.SignInScreen
import app.loopdo.desktop.ui.CenterLine
import app.loopdo.desktop.ui.BlockedScreen
import kotlinx.coroutines.launch
import app.loopdo.client.auth.AuthState
import app.loopdo.client.onboarding.hasDaySettings
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import app.loopdo.desktop.shell.TrayEntry
import java.io.File
import androidx.compose.ui.window.Tray
import app.loopdo.desktop.shell.Command
import app.loopdo.desktop.shell.SingleInstance
import app.loopdo.desktop.shell.parseCommand
import app.loopdo.desktop.shell.socketFor
import app.loopdo.desktop.shell.lockFor

/**
 * What Skia should draw with, or null to leave it. Quick add is a transparent window, and through NVIDIA's own GLX on
 * KDE/Wayland (XWayland) no frame of it reaches the screen (2026-11-25; 1.0.0 too). Through Mesa's GLX it is right, and
 * the launcher (`install-local.sh`) selects that with `__GLX_VENDOR_LIBRARY_NAME=mesa`; then OpenGL is smooth (165 fps
 * on the 2560x1440 / 165 Hz panel). Software is the fallback for any other start, but only about 27 fps there (measured
 * 2026-12-11). SKIKO_RENDER_API or -Dskiko.renderApi still decides.
 */
fun renderApiToSet(env: Map<String, String>, property: String?): String? = when {
    !property.isNullOrBlank() || !env["SKIKO_RENDER_API"].isNullOrBlank() -> null
    env["__GLX_VENDOR_LIBRARY_NAME"] == "mesa" -> "OPENGL"
    else -> "SOFTWARE"
}

fun main(args: Array<String>) {
    // Before any window exists: Skia reads it once.
    renderApiToSet(System.getenv(), System.getProperty("skiko.renderApi"))?.let { System.setProperty("skiko.renderApi", it) }
    val cmd = parseCommand(args)
    if (cmd is Command.SelfCheck) return selfCheck(File(cmd.out))
    val demo = cmd == Command.Demo
    val dir = if (demo) java.nio.file.Files.createTempDirectory("loopdo-demo").toFile() else dataDir()
    val single = SingleInstance(socketFor(dir), lockFor(dir))
    val shown = mutableStateOf(cmd != Command.Background && cmd != Command.Quick)
    val quick = mutableStateOf(cmd == Command.Quick)
    if (!single.tryServe { c -> app.loopdo.desktop.shell.route(c, shown, quick) }) {
        single.send(cmd) // the running loopdo_ shows itself (or quick add, from D3)
        return
    }
    val zoom = app.loopdo.desktop.ui.UiZoom.at(dir)
    application {
        val graph = remember { if (demo) null else DesktopGraph(dir) }
        val z = zoom.value
        // D6: the laptop rings the phone's reminders; a reminder's [write] opens quick add, [review] shows the app.
        val pings = remember { graph?.let { app.loopdo.desktop.notify.DesktopPings(it, onWrite = { quick.value = true }, onOpen = { shown.value = true }).also { p -> p.start() } } }
        remember(pings) { graph?.pings = pings }
        val pingsOn = pings?.on?.collectAsState()?.value ?: false
        val inUse = pings?.inUse?.collectAsState()?.value ?: false
        // Quick add: its own small window over whatever is open; the main window stays as it is (hidden or not).
        if (quick.value && graph != null) {
            val signedIn = graph.auth.session.collectAsState().value is AuthState.SignedIn
            val blocked = graph.sync.blocked.collectAsState().value
            val hasSettings = remember { graph.sync.db.hasDaySettings() }.collectAsState(null).value
            if (hasSettings == null && signedIn && blocked == null) Unit // still reading the database
            else if (!app.loopdo.desktop.ui.quickAllowed(signedIn, blocked, hasSettings == true)) { shown.value = true; quick.value = false }
            else {
                val qs = androidx.compose.ui.window.rememberWindowState(
                    width = 640.dp * z, height = 172.dp * z,
                    position = androidx.compose.ui.window.WindowPosition.Aligned(androidx.compose.ui.Alignment.TopCenter),
                )
                Window(onCloseRequest = { quick.value = false }, state = qs, title = "loopdo_ quick add", undecorated = true, transparent = true, onPreviewKeyEvent = zoom::handle,
                    alwaysOnTop = true, resizable = false, icon = androidx.compose.ui.res.painterResource("tray.png")) {
                    LaunchedEffect(Unit) { window.toFront(); window.requestFocus() }
                    val vm = remember { graph.popupViewModel() }
                    LaunchedEffect(z) { qs.size = androidx.compose.ui.unit.DpSize(640.dp * z, 172.dp * z) }
                    LoopDoTheme(z) { app.loopdo.desktop.ui.QuickAdd(graph, vm) { quick.value = false } }
                }
            }
        }
        // The desktop widget (Plasma): it shows the day and presses the app's own keys.
        val raise = remember { mutableStateOf(0) }
        val widget = remember { graph?.let { g -> app.loopdo.desktop.widget.WidgetBridge.start(g.scope) { app.loopdo.desktop.widget.WidgetHands(g, g.scope) { place -> g.openPlace.value = place.ifEmpty { null }; shown.value = true; raise.value++ } } } }
        // KDE's own tray (Java's gets no clicks on Plasma 6 + Wayland); Compose's Tray only where there is none.
        val kdeTray = remember { app.loopdo.desktop.shell.KdeTray.start(app.loopdo.desktop.shell.KdeTray.loadIcon(), "loopdo_", onActivate = { shown.value = true }) }
        val quit = {
            // D7: the phone rings again from now; then the database closes, and only then is the lock released (D2 review).
            pings?.let { p -> kotlinx.coroutines.runBlocking { runCatching { kotlinx.coroutines.withTimeout(5_000) { p.stopPresence() } } } }
            graph?.sync?.db?.let { db -> kotlinx.coroutines.runBlocking { runCatching { db.close() } } }
            kdeTray?.close(); widget?.close()
            single.close(); exitApplication()
        }
        // The locked tray menu, once for both trays.
        val entries = buildList {
            add(TrayEntry.Action("Open loopdo_") { shown.value = true })
            if (graph != null) add(TrayEntry.Action("Quick add") { quick.value = true })
            if (pings != null) add(TrayEntry.Action(if (pingsOn) "Reminders here: on" else "Reminders here: off") { pings.enabled = !pingsOn })
            // The locked tray's status line: who rings right now.
            if (pings != null && graph != null) {
                add(TrayEntry.Separator)
                add(TrayEntry.Info(when { !pingsOn -> "The phone rings"; inUse -> "In use, the phone stays quiet"; else -> "Not in use, the phone rings" }))
            }
            add(TrayEntry.Separator)
            add(TrayEntry.Action("Quit", quit))
        }
        if (kdeTray != null) SideEffect { kdeTray.setMenu(entries) }
        else Tray(
            icon = androidx.compose.ui.res.painterResource("tray.png"),
            tooltip = "loopdo_",
            onAction = { shown.value = true },
            menu = {
                entries.forEach { e ->
                    when (e) {
                        is TrayEntry.Action -> Item(e.label, onClick = e.onClick)
                        is TrayEntry.Info -> Item(e.label, enabled = false, onClick = {})
                        TrayEntry.Separator -> Separator()
                    }
                }
            },
        )
        val main = rememberWindowState(size = remember { firstSize(z) })
        // Closing the window keeps loopdo_ in the tray (pings and quick add need it running); [quit] really quits.
        Window(
            onCloseRequest = { shown.value = false }, visible = shown.value, title = "loopdo_",
            icon = androidx.compose.ui.res.painterResource("tray.png"),
            state = main,
            onPreviewKeyEvent = zoom::handle, onKeyEvent = app.loopdo.desktop.ui.WindowKeys::handle,
        ) {
            // Asked for from the desktop: also out of the taskbar, and above the others.
            LaunchedEffect(raise.value) { if (raise.value > 0) { main.isMinimized = false; window.toFront(); window.requestFocus() } }
            // The zoom grows the window with its content (the same layout, bigger), and its smallest size with it.
            var lastZ by remember { mutableStateOf(z) }
            LaunchedEffect(z) {
                window.minimumSize = java.awt.Dimension((1000 * z).toInt(), (640 * z).toInt())
                if (z != lastZ) { main.size = androidx.compose.ui.unit.DpSize(main.size.width * (z / lastZ), main.size.height * (z / lastZ)); lastZ = z }
            }
            LoopDoTheme(z) {
                // Every time the window is shown (start, tray, a ping, the menu entry): the pin lock checks the hour.
                LaunchedEffect(shown.value) { if (shown.value) graph?.pinLock?.windowOpened() }
                if (graph == null) DemoApp() else Root(graph, signOut = { graph.signOut() }) { app.loopdo.desktop.ui.MainApp(graph) }
            }
        }
    }
}

/** The first window: the size it was drawn for, or what the screen has room for. */
private fun firstSize(z: Float): androidx.compose.ui.unit.DpSize {
    val screen = runCatching { java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds }.getOrNull()
    return androidx.compose.ui.unit.DpSize(minOf(1440f * z, screen?.width?.times(.95f) ?: 1440f).dp, minOf(820f * z, screen?.height?.times(.95f) ?: 820f).dp)
}

/** `--demo`: the phone's sample day, nothing signed in, no network (for looks and screenshots). */
@Composable
fun DemoApp() {
    var place by remember { mutableStateOf(Place.TODAY) }
    Shell(place, { place = it }, Saved("All saved", "just now")) {
        if (place == Place.TODAY) app.loopdo.desktop.ui.TodayPane(app.loopdo.client.today.demoToday(), app.loopdo.client.today.demoLine(), app.loopdo.client.today.DemoUi, app.loopdo.desktop.ui.TodayLinks())
        else app.loopdo.desktop.ui.PageTop(place.title, "Only Today has a sample")
    }
}

/** Start-up states: sign in → (another account's changes waiting) → restoring your data… → setup on the phone → the app. */
@Composable
fun Root(g: DesktopGraph, signOut: suspend () -> Result<Unit> = { g.auth.signOut() }, signedInApp: @Composable () -> Unit) {
    val session by g.auth.session.collectAsState()
    val blocked by g.sync.blocked.collectAsState()
    val status by remember { g.sync.db.currentStatus.asFlow() }.collectAsState(g.sync.db.currentStatus)
    val hasSettings by remember { g.sync.db.hasDaySettings() }.collectAsState(false)
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val locked by g.pinLock.needed.collectAsState()
    when {
        session is AuthState.Loading -> CenterLine("One moment")
        session is AuthState.SignedOut -> SignInScreen(signIn = { e, p -> g.auth.signIn(e, p) }, google = { g.auth.signInWithGoogleBrowser() })
        blocked != null -> BlockedScreen(blocked!!) { scope.launch { signOut() } }
        status.hasSynced != true && !hasSettings -> CenterLine("Restoring your data")
        !hasSettings -> CenterLine("Finish setting up loopdo_ on your phone first. This laptop then takes its day end and time zone from there.")
        // The pin lock (owner) covers the app, which stays alive underneath (review I2). "forgot?" signs out and removes
        // the pin only once the sign-out really happened.
        else -> app.loopdo.desktop.ui.LockLayer(locked, lockScreen = { app.loopdo.desktop.ui.LockedScreen(g.pinLock) { signOut().isSuccess } }) { signedInApp() }
    }
}

/** Renders the window off-screen to a PNG (no display needed), a few seconds in, for checking against the locked mockups. */
fun selfCheck(out: File, width: Int = 1440, height: Int = 820, content: @Composable () -> Unit = { DemoApp() }) {
    val scene = ImageComposeScene(width, height, Density(1f)) { LoopDoTheme { content() } }
    scene.render(0); scene.render(16_000_000)
    val img = scene.render(3_000_000_000)
    out.parentFile?.mkdirs()
    out.writeBytes(img.encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes)
    scene.close()
    println("self-check: wrote ${out.absolutePath}")
}
