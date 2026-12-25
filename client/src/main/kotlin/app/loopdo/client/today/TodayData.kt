package app.loopdo.client.today

import app.loopdo.client.life.TrackerPrefs
import app.loopdo.client.life.cash
import app.loopdo.client.life.num
import app.loopdo.client.life.trackerPrefs
import app.loopdo.client.life.water
import app.loopdo.shared.life.Tracker
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import com.powersync.PowerSyncDatabase
import com.powersync.db.SqlCursor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** Everything the today screen reads, as one snapshot of the phone's database. */
data class TodayRows(
    val versions: List<DaySettingsVersion>,
    val onboardedAt: Instant?,
    val habits: List<HabitRow>,
    val schedules: List<ScheduleRow>,
    val logs: List<LogRow>,
    val tasks: List<TaskRow>,
    val lists: List<ListRow>,
    val journalDays: Set<LocalDate>,
    val activeDays: Set<LocalDate>,
    /** M8: live weekly focus rows. */
    val focus: List<app.loopdo.shared.stats.Focus> = emptyList(),
)

/** Postgres timestamptz as PowerSync syncs it ("2026-11-15 13:12:00+00") or ISO-8601. */
fun parseInstant(s: String): Instant {
    val iso = s.trim().replace(' ', 'T').replace(Regex("([+-]\\d{2})$"), "$1:00")
    return OffsetDateTime.parse(iso).toInstant()
}

/** smallint[] as JSON ("[1,3]") or Postgres ("{1,3}") text; ISO weekday numbers. */
/** habit_schedules.recurrence: "daily" | "weekdays" | "paused" (M5). */
fun parseRecurrence(s: String?): Recurrence = when (s) {
    "weekdays" -> Recurrence.WEEKDAYS
    "paused" -> Recurrence.PAUSED
    else -> Recurrence.DAILY
}

fun parseWeekdays(s: String?): Set<DayOfWeek> =
    Regex("\\d+").findAll(s.orEmpty()).map { DayOfWeek.of(it.value.toInt()) }.toSet()

private fun SqlCursor.str(i: Int) = getString(i)
private fun SqlCursor.date(i: Int) = getString(i)?.let { LocalDate.parse(it.take(10)) }
private fun SqlCursor.time(i: Int) = getString(i)?.let(LocalTime::parse)
private fun SqlCursor.int(i: Int) = getLong(i)?.toInt() ?: 0

data class JournalEntry(val text: String, val mood: Int?)

/** The days whose journal has something (the journal streak's rule); also the reminders' "journal written" (M7). */
const val JOURNAL_DAYS_SQL =
    "SELECT loopdo_date FROM journal_entries WHERE trim(text) <> '' OR id IN (SELECT entry_id FROM journal_photos)" +
        " OR id IN (SELECT entry_id FROM journal_lines WHERE deleted_at IS NULL AND trim(text) <> '')"

class TodayData(private val db: PowerSyncDatabase) {
    private val versionsSql = "SELECT effective_at, time_zone, day_end, floor_date FROM day_settings_versions"
    private fun version(c: SqlCursor) = DaySettingsVersion(
        parseInstant(c.str(0)!!), DaySettings(ZoneId.of(c.str(1)!!), LocalTime.parse(c.str(2)!!)), c.date(3),
    )

    /** [date]'s journal entry, or null if none was written. */
    suspend fun journalOn(date: LocalDate): JournalEntry? =
        db.getOptional("SELECT text, mood FROM journal_entries WHERE loopdo_date = ?", listOf(date.toString())) {
            JournalEntry(it.getString(0).orEmpty(), it.getLong(1)?.toInt())
        }

    /** For the actions: the settings history right now (not a watched copy). */
    suspend fun versionsNow(): List<DaySettingsVersion> = db.getAll(versionsSql) { version(it) }

    /** The settings history, watched (M8 stats). */
    fun versionsFlow(): kotlinx.coroutines.flow.Flow<List<DaySettingsVersion>> = db.watch(versionsSql) { version(it) }

    private val journalDaysSql = JOURNAL_DAYS_SQL

    /**
     * What was done on [date] and in the four weeks before it (the display's gray), with the words the display says when
     * touched. A habit counts once, at its latest tap. Trackers that are switched off stay out.
     */
    fun actionsOn(date: LocalDate): Flow<List<DayAction>> {
        val from = date.minusDays(USUAL_DAYS.toLong()).toString(); val to = date.toString()
        return combine(
            db.watch("SELECT settings FROM profiles LIMIT 1") { trackerPrefs(it.str(0)) },
            db.watch(
                """SELECT 'HABIT', l.completed_at, l.loopdo_date, l.id, h.id, h.title, l.count, h.target, h.unit, h.kind FROM habit_logs l JOIN habits h ON h.id = l.habit_id
                     WHERE l.count > 0 AND l.completed_at IS NOT NULL AND l.loopdo_date BETWEEN ? AND ?
                   UNION ALL SELECT 'TASK', completed_at, completed_on, id, NULL, title, 0, 0, NULL, NULL FROM tasks WHERE completed_at IS NOT NULL AND completed_on BETWEEN ? AND ?
                   UNION ALL SELECT 'JOURNAL', l.stamped_at, e.loopdo_date, l.id, NULL, NULL, 0, 0, NULL, NULL FROM journal_lines l JOIN journal_entries e ON e.id = l.entry_id
                     WHERE l.deleted_at IS NULL AND l.stamped_at IS NOT NULL AND e.loopdo_date BETWEEN ? AND ?
                   UNION ALL SELECT 'WATER', logged_at, loopdo_date, id, NULL, NULL, ml, 0, NULL, NULL FROM water_logs WHERE deleted_at IS NULL AND loopdo_date BETWEEN ? AND ?
                   UNION ALL SELECT 'FOOD', logged_at, loopdo_date, id, NULL, what, kcal, part, NULL, NULL FROM food_logs WHERE deleted_at IS NULL AND loopdo_date BETWEEN ? AND ?
                   UNION ALL SELECT 'PAGES', logged_at, loopdo_date, id, NULL, NULL, pages, 0, NULL, NULL FROM reading_logs WHERE deleted_at IS NULL AND loopdo_date BETWEEN ? AND ?
                   UNION ALL SELECT 'SPEND', logged_at, loopdo_date, id, NULL, what, amount, 0, NULL, NULL FROM spends WHERE deleted_at IS NULL AND loopdo_date BETWEEN ? AND ?""",
                List(7) { listOf(from, to) }.flatten(),
            ) { c -> listOf(c.str(0), c.str(1), c.str(2), c.str(3), c.str(4), c.str(5), c.getLong(6) ?: 0L, c.getLong(7) ?: 0L, c.str(8), c.str(9)) },
        ) { prefs, rows -> (prefs.firstOrNull() ?: TrackerPrefs()).let { p -> rows.mapNotNull { action(it, p) } } }
    }

    private fun action(r: List<Any?>, p: TrackerPrefs): DayAction? {
        val kind = DayAction.Kind.valueOf(r[0] as String); val title = r[5] as String?; val n = r[6] as Long; val of = r[7] as Long
        val tracker = when (kind) { DayAction.Kind.WATER -> Tracker.WATER; DayAction.Kind.FOOD -> Tracker.FOOD; DayAction.Kind.PAGES -> Tracker.READING; DayAction.Kind.SPEND -> Tracker.MONEY; else -> null }
        if (tracker != null && !p.on(tracker)) return null
        val (words, strength) = when (kind) {
            DayAction.Kind.HABIT -> if (r[9] == "count") "$title, $n${(r[8] as String?)?.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()}" to .45f + .45f * (n.toFloat() / of.coerceAtLeast(1)).coerceAtMost(1f) else title.orEmpty() to kind.strength
            DayAction.Kind.WATER -> "Water, ${water(n, p.ounces)}" to kind.strength
            DayAction.Kind.FOOD -> "Food, ${num(n)} kcal" to (.18f + n * .00105f).coerceIn(.35f, .95f)
            DayAction.Kind.PAGES -> count(n) to kind.strength
            DayAction.Kind.SPEND -> "Spent ${cash(n, p.currency)}${title?.let { ", $it" }.orEmpty()}" to kind.strength
            DayAction.Kind.JOURNAL -> "A line in the journal" to kind.strength
            else -> title.orEmpty() to kind.strength
        }
        val color = if (kind == DayAction.Kind.FOOD) listOf("yellow", "orange", "pink", "violet").getOrNull(of.toInt()) else null
        return DayAction(parseInstant(r[1] as String), kind, strength, r[4] as String?, words, r[3] as String, LocalDate.parse((r[2] as String).take(10)), color)
    }
    private fun count(pages: Long) = if (pages == 1L) "1 page" else "$pages pages"

    fun rows(): Flow<TodayRows> {
        val flows: List<Flow<List<Any>>> = listOf(
            db.watch(versionsSql) { version(it) },
            db.watch("SELECT onboarded_at FROM profiles WHERE onboarded_at IS NOT NULL") { parseInstant(it.str(0)!!) },
            db.watch("SELECT id, title, kind, target, reminder_time, archived_on, sort_order, step, unit, deleted_at, color FROM habits") {
                HabitRow(it.str(0)!!, it.str(1)!!, if (it.str(2) == "count") HabitKind.COUNT else HabitKind.YES_NO,
                    it.int(3).coerceAtLeast(1), it.time(4), it.date(5), it.int(6),
                    step = it.int(7).coerceAtLeast(1), unit = it.str(8)?.takeIf { u -> u.isNotBlank() }, deletedAt = it.str(9)?.let(::parseInstant), color = it.str(10))
            },
            db.watch("SELECT habit_id, valid_from, recurrence, weekdays, target FROM habit_schedules") {
                ScheduleRow(it.str(0)!!, it.date(1)!!, parseRecurrence(it.str(2)), parseWeekdays(it.str(3)), it.getLong(4)?.toInt())
            },
            db.watch("SELECT habit_id, loopdo_date, count, verified FROM habit_logs") {
                LogRow(it.str(0)!!, it.date(1)!!, it.int(2), it.getLong(3) != 0L)
            },
            // Recurring templates are not tasks of their own (M4); long-done tasks are not shown.
            db.watch(
                """SELECT t.id, t.list_id, t.title, t.due_date, t.due_time, t.completed_on, t.sort_order, t.template_id, t.occurrence_date,
                          (SELECT max(c.occurrence_date) FROM tasks c WHERE t.template_id IS NOT NULL AND c.template_id = t.template_id AND c.completed_on IS NOT NULL),
                          t.skipped_on,
                          (SELECT p.skip_if_missed FROM tasks p WHERE p.id = t.template_id)
                   FROM tasks t
                   WHERE t.repeat_rule IS NULL AND (t.completed_on IS NULL OR t.completed_on >= date('now', '-3 days'))""",
            ) { TaskRow(it.str(0)!!, it.str(1), it.str(2)!!, it.date(3), it.time(4), it.date(5), it.int(6), it.str(7), it.date(8), it.date(9), it.date(10), (it.getLong(11) ?: 0L) != 0L) },
            db.watch("SELECT id, name, sort_order FROM lists") { ListRow(it.str(0)!!, it.str(1)!!, it.int(2)) },
            db.watch(journalDaysSql) { it.date(0)!! },
            // Active day (spec 6.4): any habit tick, task completion or journal entry.
            db.watch(
                """SELECT loopdo_date FROM habit_logs WHERE count > 0
                   UNION SELECT completed_on FROM tasks WHERE completed_on IS NOT NULL
                   UNION $journalDaysSql""",
            ) { it.date(0)!! },
            db.watch("SELECT id, week_start, kind, item_id, title, goal, deadline FROM weekly_focus WHERE deleted_at IS NULL") {
                app.loopdo.shared.stats.Focus(
                    it.str(0)!!, it.date(1)!!, if (it.str(2) == "task") app.loopdo.shared.stats.FocusKind.TASK else app.loopdo.shared.stats.FocusKind.HABIT,
                    it.str(3)!!, it.str(4)!!, it.getLong(5)?.toInt(), it.date(6),
                )
            },
        )
        @Suppress("UNCHECKED_CAST")
        return combine(flows) { r ->
            TodayRows(
                versions = r[0] as List<DaySettingsVersion>,
                onboardedAt = (r[1] as List<Instant>).firstOrNull(),
                habits = r[2] as List<HabitRow>,
                schedules = r[3] as List<ScheduleRow>,
                logs = r[4] as List<LogRow>,
                tasks = r[5] as List<TaskRow>,
                lists = r[6] as List<ListRow>,
                journalDays = (r[7] as List<LocalDate>).toSet(),
                activeDays = (r[8] as List<LocalDate>).toSet(),
                focus = r[9] as List<app.loopdo.shared.stats.Focus>,
            )
        }
    }
}

/**
 * The today model at [now] and when that day ends, or null before the day settings have
 * synced. The today screen and the widget both build "today" through this one function.
 */
fun TodayRows.toModel(now: Instant): Pair<TodayModel, Instant>? {
    if (versions.isEmpty()) return null
    val dateAt = app.loopdo.shared.day.dateResolver(versions)
    val today = dateAt(now)
    val end = app.loopdo.shared.day.dayEndAt(versions, now)
    return buildToday(
        now = now, dateAt = dateAt, dayEndAt = end,
        since = onboardedAt?.let(dateAt)?.coerceAtMost(today) ?: today,
        habits = habits, schedules = schedules, logs = logs, tasks = tasks, lists = lists,
        journalDays = journalDays, activeDays = activeDays, focus = focus,
    ) to end
}
