package app.loopdo.desktop

import app.loopdo.look.Hue
import app.loopdo.look.Glow
import app.loopdo.look.DayLight
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import androidx.compose.ui.ImageComposeScene
import app.loopdo.desktop.ui.Mono
import app.loopdo.look.*
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.time.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertTrue

class LookTest {
    /** Every colour that carries words is readable on the lightest and darkest ground it is used on (WCAG 4.5:1). */
    @Test fun wordsAreReadable() {
        fun ratio(a: Color, b: Color): Float { val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending(); return (hi + .05f) / (lo + .05f) }
        val grounds = listOf(Look.plate0, Look.plate1, Look.cap0, Look.cap1, Look.pocket0, Look.pocket1, Color.Black)
        for ((name, c) in listOf("ink" to Look.ink, "dim" to Look.dim, "lit" to Look.lit, "say" to Look.say, "green" to Look.green, "hot" to Look.hot, "amber" to Look.amber))
            for (g in grounds) assertTrue(ratio(c, g) >= 4.5f, "$name on $g is ${ratio(c, g)}")
        assertTrue(ratio(Look.paleInk, Color(0xFFC9CDD8)) >= 4.5f)
    }

    /** A sheet with every part, written to build/look.png to compare with the locked mockup. */
    @Test fun sampler() {
        val swells = listOf(.14f to .8f, .17f to .5f, .22f to .35f, .295f to .4f, .377f to .55f, .51f to .4f, .61f to .45f, .626f to .9f).mapIndexed { i, (at, high) -> Glow("$i", at, high, Hue.PICK[i % 9]) }
        ImageComposeScene(820, 900, Density(1f)) {
            LookTheme(Mono) {
                Row(Modifier.fillMaxSize().background(Color.Black), Arrangement.spacedBy(2.dp)) {
                    Column(Modifier.width(400.dp).fillMaxHeight()) {
                        Column(Modifier.fillMaxWidth().plate(bottom = Look.plate0).padding(13.dp, 8.dp)) {
                            Glass(Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(17.dp, 12.dp, 17.dp, 8.dp)) {
                                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { Txt("Tue 22 Dec", style = type.date); Txt("7h 20m left", style = type.small, color = Look.say) }
                                    DayLight(swells, List(60) { .3f }, .69f, listOf(.17f to "08", .33f to "12", .5f to "16", .67f to "20", .83f to "00"), "")
                                }
                            }
                        }
                        Column(Modifier.fillMaxWidth().fillMaxHeight().padding(top = 2.dp).pocket().padding(16.dp)) {
                            Label("Habits", "2 of 4", first = true)
                            PadGrid(listOf(0, 1, 2, 3)) { i, m ->
                                when (i) {
                                    0 -> Pad("Meditate", "12 days", Hue.MAGENTA, 1, 1, true, false, "", {}, m) {}
                                    1 -> Pad("Vocab", "words", Hue.CYAN, 5, 8, false, false, "", {}, m) {}
                                    2 -> Pad("Read before bed - 30 min", "22:30", Hue.YELLOW, 0, 1, true, false, "", {}, m) {}
                                    else -> Pad("Gym", "2 of 4 this week", Hue.TEAL, 0, 1, true, true, "", {}, m) {}
                                }
                            }
                            Label("Tasks", "3 left")
                            listOf(Triple("Pay rent", false, true), Triple("Call home", true, false), Triple("Fix the bike brake", false, false)).forEachIndexed { i, (t, d, l) ->
                                Row(Modifier.fillMaxWidth().groove(i > 0), verticalAlignment = Alignment.CenterVertically) { Socket(d, l, t) {}; Txt(t, Modifier.weight(1f), color = if (d) Look.dim else Look.ink); Txt(if (l) "since Sat" else "21:30", style = type.meta, color = if (l) Look.hot else Look.dim) }
                            }
                            More("7 more in your lists") {}
                        }
                    }
                    Column(Modifier.fillMaxWidth().fillMaxHeight().plate().padding(16.dp), Arrangement.spacedBy(14.dp)) {
                        Keys { Key("Today", on = true) {}; Key("Tomorrow") {}; Key("Save", kind = Kind.PALE) {}; Key("Delete", kind = Kind.HOT) {}; Key("Cancel", kind = Kind.TEXT) {}; RoundKey(Icons.back, "") {}; Key("Off", enabled = false) {} }
                        Selector(listOf(0 to "Today", 1 to "Feed", 2 to "Calendar"), 1) {}
                        DayKeys(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)) {}
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) { Switch(true, "a") {}; Switch(false, "b") {}; Odometer("34", 0); Odometer("128"); Odometer("12", 2) }
                        Well("", {}, "What's happening?", before = { Txt("20:40", style = type.meta) })
                        MoodKeys(4) {}
                        Lamps(listOf(Lamp.DONE, Lamp.MISSED, Lamp.FROZEN, Lamp.NOT_DUE, Lamp.ASK, Lamp.OPEN))
                        Meter("Meditate", 91); Balance("No journal", -.7f, "−0.7")
                        WeekHead()
                        MonthGrid(1, (1..13).toList()) { d ->
                            DayTile(d, listOf(DayFace.DONE, DayFace.DONE, DayFace.MISSED, DayFace.FROZEN, DayFace.WRITTEN, DayFace.WRITTEN, DayFace.PLAIN)[d % 7], d == 9, d > 11, Modifier.weight(1f), mood = d % 6, ask = d == 7, words = "")
                        }
                        Box(Modifier.fillMaxWidth()) { AddKey("Add", Modifier.align(Alignment.CenterEnd)) {} }
                        Tell("Water 6 of 8", action = "Undo")
                    }
                }
            }
        }.use { s ->
            s.render(0); val img = s.render(3_000_000_000)
            val f = File("build/look.png"); f.writeBytes(img.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            assertTrue(f.length() > 20_000)
        }
    }
}
