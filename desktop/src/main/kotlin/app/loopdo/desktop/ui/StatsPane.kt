package app.loopdo.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.loopdo.client.stats.PickItem
import app.loopdo.client.stats.ReviewUi
import app.loopdo.client.stats.StatsUi
import app.loopdo.client.stats.weekRange
import app.loopdo.look.Fact
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Label
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Txt
import app.loopdo.look.plate
import app.loopdo.look.type
import app.loopdo.screens.Completions
import app.loopdo.screens.FocusPicker
import app.loopdo.screens.HowItWent
import app.loopdo.screens.LastWeekSaid
import app.loopdo.screens.MoodAndHabits
import app.loopdo.screens.NextWeek
import app.loopdo.screens.WeekSummary
import app.loopdo.screens.YearGlass
import app.loopdo.shared.stats.PixelMode
import app.loopdo.shared.stats.isoWeek
import java.util.Locale

/** What the stats screen asks for (the shared StatsViewModel). */
interface StatsActions {
    fun setMode(m: PixelMode)
    fun shiftYear(by: Int)
    fun setLast30(on: Boolean)
    fun openReview()
}

/** What the weekly review asks for. */
interface ReviewActions {
    fun page(by: Int)
    fun close()
    fun addFocus(item: PickItem, goal: Int?)
    fun removeFocus(id: String)
}

/** The year across the top; this week, what you promised and what goes with your mood, and how often things are done. */
@Composable
fun StatsPane(s: StatsUi, thisWeek: ReviewUi?, act: StatsActions) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(2.dp)) {
    val mood = s.mode == PixelMode.MOOD
    PageTop("Stats", if (mood) "Brighter is a better mood" else "Bright is a perfect day, dim an active one") {
        Selector(listOf(PixelMode.MOOD to "Mood", PixelMode.PERFECT to "Perfect days"), s.mode, Modifier.width(300.dp), act::setMode)
        RoundKey(Icons.back, "${s.year - 1}") { act.shiftYear(-1) }
        Txt("${s.year}", style = type.key)
        RoundKey(Icons.fwd, "${s.year + 1}", enabled = s.year < s.today.year) { act.shiftYear(1) }
    }
    Box(Modifier.fillMaxWidth().plate().padding(19.dp, 16.dp)) { YearGlass(s, dot = 11.dp) }
    Row(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(2.dp)) {
        Pocket(1f) {
            Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt("Week ${s.week.number}", style = type.body.copy(fontWeight = FontWeight.Bold)); Note(weekRange(s.week.start)) }
                Key("Review", after = Icons.fwd, onClick = act::openReview)
            }
            WeekSummary(s.week)
            Label("${s.year} so far")
            val cells = s.pixels.flatMap { it.toList() }.filter { it > 0 }
            if (mood) { Fact("Days with a mood", "${cells.size}", first = true); Fact("Average mood", if (cells.isEmpty()) "None yet" else "%.1f of 5".format(Locale.ENGLISH, cells.average())) }
            else { Fact("Perfect days", "${cells.count { it == 2 }}", first = true); Fact("Active days", "${cells.size}") }
        }
        Pocket(1f) {
            if (thisWeek != null) LastWeekSaid(thisWeek, first = true)
            Label("Mood and habits", "last 90 days"); MoodAndHabits(s)
        }
        Pocket(1f) {
            Label("Completion", first = true)
            Selector(listOf(true to "30 days", false to "All time"), s.last30, onChoose = act::setLast30)
            Gap(11); Completions(s)
        }
    }
}

/** One week looked back on, and the focus for the next. */
@Composable
fun ReviewPane(r: ReviewUi, act: ReviewActions) {
    var picking by remember { mutableStateOf(false) }
    val w = r.review
    Page({
        PageTop("Week ${w.number}", weekRange(w.start) + if (r.isLastDay) ", today is its last day" else "", onBack = act::close) {
            RoundKey(Icons.back, "Week ${w.prevNumber}") { act.page(-1) }
            RoundKey(Icons.fwd, "Week ${isoWeek(w.start.plusDays(7))}", enabled = r.canGoForward) { act.page(1) }
        }
    }) {
        Pocket(1.2f) { HowItWent(r) }
        Pocket(1f) { LastWeekSaid(r, first = true); NextWeek(r, act::removeFocus) { picking = true } }
    }
    if (picking) FocusPicker(r, { item, goal -> act.addFocus(item, goal); picking = false }) { picking = false }
}
