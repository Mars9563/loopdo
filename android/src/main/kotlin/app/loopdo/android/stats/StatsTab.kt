package app.loopdo.android.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.loopdo.android.ui.Gap
import app.loopdo.android.ui.Heading
import app.loopdo.android.ui.Page
import app.loopdo.android.ui.Say
import app.loopdo.client.stats.ReviewUi
import app.loopdo.client.stats.StatsUi
import app.loopdo.client.stats.StatsViewModel
import app.loopdo.client.stats.weekRange
import app.loopdo.look.Icons
import app.loopdo.look.Key
import app.loopdo.look.Label
import app.loopdo.look.Note
import app.loopdo.look.RoundKey
import app.loopdo.look.Selector
import app.loopdo.look.Txt
import app.loopdo.look.type
import app.loopdo.screens.Completions
import app.loopdo.screens.FocusPicker
import app.loopdo.screens.HowItWent
import app.loopdo.screens.LastWeekSaid
import app.loopdo.screens.MoodAndHabits
import app.loopdo.screens.NextWeek
import app.loopdo.screens.WeekSummary
import app.loopdo.screens.YearGlass
import app.loopdo.screens.YearNote
import app.loopdo.shared.stats.PixelMode
import app.loopdo.shared.stats.isoWeek

/** The stats tab, and the weekly review on top of it. [openReview]: the Sunday reminder's Review. */
@Composable
fun StatsTab(vm: StatsViewModel, openReview: Boolean, onLinkHandled: () -> Unit) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val review by vm.review.collectAsStateWithLifecycle()
    val scroll = rememberScrollState()
    LaunchedEffect(openReview, stats != null) { if (openReview && stats != null) { vm.openReview(); onLinkHandled() } }
    val r = review; val s = stats
    if (r != null) ReviewPage(r, vm) else if (s != null) StatsPage(s, vm, scroll) else Page({ Heading("Stats") }) {}
}

@Composable
private fun StatsPage(s: StatsUi, vm: StatsViewModel, scroll: androidx.compose.foundation.ScrollState) = Page(
    header = {
        Heading("Stats", right = {
            RoundKey(Icons.back, "${s.year - 1}") { vm.shiftYear(-1) }
            Txt("${s.year}", style = type.key)
            RoundKey(Icons.fwd, "${s.year + 1}", enabled = s.year < s.today.year) { vm.shiftYear(1) }
        })
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
            YearGlass(s, Modifier.padding(bottom = 16.dp))
            Selector(listOf(PixelMode.MOOD to "Mood", PixelMode.PERFECT to "Perfect days"), s.mode) { vm.setMode(it) }
        }
    },
    scroll = scroll,
) {
    YearNote(s.mode)
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(top = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Txt("Week ${s.week.number}", style = type.body.copy(fontWeight = FontWeight.Bold)); Note(weekRange(s.week.start)) }
        Key("Review", after = Icons.fwd) { vm.openReview() }
    }
    WeekSummary(s.week)
    Label("Mood and habits", "last 90 days"); MoodAndHabits(s)
    Label("Completion"); Selector(listOf(true to "30 days", false to "All time"), s.last30) { vm.setLast30(it) }
    Gap(11.dp); Completions(s)
}

@Composable
private fun ReviewPage(r: ReviewUi, vm: StatsViewModel) {
    val message by vm.message.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    val w = r.review
    Page(
        header = {
            Heading("Week ${w.number}", weekRange(w.start) + if (r.isLastDay) ", today is its last day" else "", onBack = { vm.closeReview() }, right = {
                RoundKey(Icons.back, "Week ${w.prevNumber}") { vm.page(-1) }
                RoundKey(Icons.fwd, "Week ${isoWeek(w.start.plusDays(7))}", enabled = r.canGoForward) { vm.page(1) }
            })
        },
        onBack = { vm.closeReview() }, say = message?.let { Say(it, it.hashCode().toLong(), bad = true) { vm.dismissMessage() } },
    ) {
        HowItWent(r); LastWeekSaid(r); NextWeek(r, { vm.removeFocus(it) }) { picking = true }
    }
    if (picking) FocusPicker(r, { item, goal -> vm.addFocus(item, goal); picking = false }) { picking = false }
}
