package app.loopdo.desktop

import app.loopdo.client.life.Book
import app.loopdo.client.life.Category
import app.loopdo.client.life.Drink
import app.loopdo.client.life.Feed
import app.loopdo.client.life.Goal
import app.loopdo.client.life.GoalLink
import app.loopdo.client.life.Goals
import app.loopdo.client.life.Life
import app.loopdo.client.life.LifeHands
import app.loopdo.client.life.LifeRows
import app.loopdo.client.life.LifeUi
import app.loopdo.client.life.Meal
import app.loopdo.client.life.Night
import app.loopdo.client.life.Pages
import app.loopdo.client.life.Reading
import app.loopdo.client.life.Spend
import app.loopdo.client.life.TrackerPrefs
import app.loopdo.client.life.WeighIn
import app.loopdo.client.today.HabitRow
import app.loopdo.client.today.LogRow
import app.loopdo.client.today.ScheduleRow
import app.loopdo.client.today.TaskRow
import app.loopdo.client.today.TodayRows
import app.loopdo.client.today.toModel
import app.loopdo.look.Cloth
import app.loopdo.shared.day.DaySettings
import app.loopdo.shared.day.DaySettingsVersion
import app.loopdo.shared.habit.HabitKind
import app.loopdo.shared.habit.Recurrence
import app.loopdo.shared.life.GoalKind
import app.loopdo.shared.life.Target
import app.loopdo.shared.life.Tracker
import java.lang.reflect.Proxy
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The account of the locked pictures: Tue 22 Dec 2026, 20:40. */
object LifeSample {
    val today: LocalDate = LocalDate.of(2026, 12, 22)
    val zone: ZoneId = ZoneId.of("Asia/Kolkata")
    private val r = java.util.Random(7)
    fun id(n: Int) = "00000000-0000-0000-0000-%012d".format(n)
    private fun at(d: LocalDate, t: String): Instant = d.atTime(LocalTime.parse(t)).atZone(zone).toInstant()
    private val first = LocalDate.of(2026, 7, 1)
    private val days = generateSequence(first) { it.plusDays(1) }.takeWhile { it <= today }.toList()

    private val drinks = days.flatMap { d ->
        if (d == today) listOf("08:10" to 250, "10:35" to 250, "13:05" to 350, "17:20" to 250).mapIndexed { i, (t, ml) -> Drink("w$i", d, at(d, t), ml) }
        else if (d.dayOfMonth in listOf(5, 12, 13)) emptyList() else (0 until 5 + r.nextInt(6)).map { Drink("w$d$it", d, at(d, "%02d:10".format(8 + it)), listOf(250, 250, 350)[r.nextInt(3)]) }
    }
    private val nights = days.filter { it.dayOfMonth != 9 }.map { d -> Night("n$d", d, Math.floorMod(1435 + r.nextInt(70) - 35, 1440), 425 + r.nextInt(60) - 30) }
    private val meals = days.flatMap { d ->
        if (d == today) listOf(Meal("m1", d, 0, at(d, "08:20"), 420, "Poha and tea"), Meal("m2", d, 1, at(d, "13:10"), 640, "Dal, rice, curd"))
        else if (d.dayOfMonth == 13) emptyList() else (0..3).filter { r.nextInt(10) < listOf(9, 10, 7, 9)[it] }.map { Meal("m$d$it", d, it, at(d, "%02d:00".format(listOf(8, 13, 18, 22)[it])), listOf(400, 640, 260, 700)[it] + r.nextInt(120) - 60, null) }
    }
    private val now = listOf("コンビニ人間|村田沙耶香|163|bone", "The Hobbit|J.R.R. Tolkien|310|moss", "1984|George Orwell|328|oxblood", "こころ|夏目漱石|378|slate", "Dune|Frank Herbert|612|ochre", "Kitchen|Banana Yoshimoto|152|plum", "Piranesi|Susanna Clarke|245|teal", "Atomic Habits|James Clear|320|bone", "Norwegian Wood|Haruki Murakami|296|oxblood", "吾輩は猫である|夏目漱石|610|navy", "The Stranger|Albert Camus|123|slate")
    private val then = listOf("Klara and the Sun|Kazuo Ishiguro|303|oxblood", "The Midnight Library|Matt Haig|288|plum", "人間失格|太宰治|185|rose", "Circe|Madeline Miller|393|moss", "Deep Work|Cal Newport|296|plum", "コーヒーが冷めないうちに|川口俊和|348|rust", "The Martian|Andy Weir|369|ochre", "Educated|Tara Westover|334|teal", "Brave New World|Aldous Huxley|268|teal", "Sapiens|Yuval Noah Harari|443|plum", "雪国|川端康成|158|slate", "The Secret History|Donna Tartt|559|navy", "Never Let Me Go|Kazuo Ishiguro|288|rust", "Exhalation|Ted Chiang|350|rust", "Animal Farm|George Orwell|112|ochre", "The Pragmatic Programmer|Hunt, Thomas|352|plum", "金閣寺|三島由紀夫|330|moss", "Snow Crash|Neal Stephenson|440|oxblood", "The Housekeeper|Yoko Ogawa|180|slate")
    private fun book(id: String, s: String, order: Int) = s.split('|').let { (t, a, p, c) -> Book(id, t, a, p.toInt(), c, order) }
    private val desk = listOf(book("kafka", "Kafka on the Shore|Haruki Murakami|505|navy", 200), book("yotsuba", "よつばと！ 1|あずまきよひこ|224|moss", 201))
    private val pile = listOf("Project Hail Mary|Andy Weir|476|ochre", "銀河鉄道の夜|宮沢賢治|357|plum", "The Name of the Wind|Patrick Rothfuss|662|oxblood").mapIndexed { i, s -> book("pile$i", s, 210 + i) }
    private val shelf = now.mapIndexed { i, s -> Triple(book("a$i", s, i), LocalDate.of(2026, 1 + i, 3), LocalDate.of(2026, 1 + i, 17)) } +
        (2025 downTo 2020).flatMap { y -> then.mapIndexed { i, s -> Triple(book("b$y$i", s, 20 + i).let { if (y == 2025) it else it.copy(cloth = Cloth.entries[(i * 7 + y) % 11].key) }, LocalDate.of(y, 1 + i * 12 / 19, 2), LocalDate.of(y, 1 + i * 12 / 19, 9 + i % 12)) } }
    private val reads = shelf.map { (b, from, to) -> Reading("r${b.id}", b.id, from, to, at(to, "21:00")) } + Reading("rk", "kafka", today.minusDays(18), null, at(today, "09:00")) + Reading("ry", "yotsuba", today.minusDays(6), null, at(today, "08:00"))
    private val pages = days.filter { it > today.minusDays(18) }.map { Pages("p$it", "rk", it, at(it, "21:00"), 4 + (it.dayOfMonth * 13) % 27) }.let { l -> l + Pages("p0", "rk", today.minusDays(18), at(today, "09:00"), 312 - l.sumOf { it.pages }) } + Pages("py", "ry", today.minusDays(2), at(today, "09:10"), 41)
    private val categories = listOf("Food", "Travel", "Daily essentials", "Fun", "Study").mapIndexed { i, n -> Category("c$i", n, i, false) }
    private var n = 0
    private fun s(day: Int, what: String, c: Int, a: Int, month: Int = 12) = Spend("s${n++}", LocalDate.of(2026, month, day), at(LocalDate.of(2026, month, day), "%02d:%02d".format(9 + n % 12, n % 60)), "c$c", what, a * 100L)
    private val friends = listOf("Aman", "Riya", "Kabir", "Sara").mapIndexed { i, n -> app.loopdo.client.life.Friend("f$i", n, i, false) }
    /** The third and the seventh spend were shared. */
    private val shares = listOf(app.loopdo.client.life.Share("s2", "f0", 540_00), app.loopdo.client.life.Share("s2", "f1", 540_00), app.loopdo.client.life.Share("s6", "f0", 280_00), app.loopdo.client.life.Share("s6", "f1", 280_00))
    private val payments = listOf(app.loopdo.client.life.Payment("h1", "f2", LocalDate.of(2026, 12, 15), at(LocalDate.of(2026, 12, 15), "10:00"), -260_00, null), app.loopdo.client.life.Payment("h2", "f2", LocalDate.of(2026, 12, 19), at(LocalDate.of(2026, 12, 19), "10:00"), 500_00, "Lent for a ticket"))
    private fun Spend.shared() = when (id) { "s2" -> copy(bill = 1620_00, paidBy = "f0"); "s6" -> copy(bill = 840_00); else -> this }
    private val spends = (listOf(s(22, "Auto to the station", 1, 60), s(22, "Vegetables", 0, 180), s(21, "Dinner with friends", 0, 540), s(20, "Milk and bread", 0, 95), s(20, "Soap and shampoo", 2, 310), s(19, "Phone recharge", 2, 299), s(18, "Movie", 3, 280), s(17, "Groceries", 0, 860),
        s(15, "Notebook and pens", 4, 230), s(14, "Lunch", 0, 220), s(13, "Bus pass", 1, 450), s(11, "Kanji book", 4, 600), s(10, "Rice and dal", 0, 780), s(8, "Coffee", 0, 160), s(7, "Detergent", 2, 390), s(6, "Snacks", 3, 190), s(5, "Cab", 1, 360), s(3, "Groceries", 0, 950), s(1, "Dinner", 0, 500)) +
        listOf(7 to 10800, 8 to 13700, 9 to 9600, 10 to 13300, 11 to 10400).flatMap { (m, all) -> (1..15).map { s(it * 2 - 1, "Things", it % 5, all / 15, m) } }).map { it.shared() }

    private fun goal(n: Int, title: String, end: String?, after: Int? = null, jlpt: Int? = null, kind: GoalKind = GoalKind.GOAL, year: Int? = null, target: Long? = null, direction: String? = null) =
        Goal(id(n), title, kind, year, end?.let(LocalDate::parse), after?.let(::id), target, direction, jlpt, n, null, emptyMap(), emptyMap())
    private val goals = listOf(goal(1, "JLPT N5", "2027-07-04", jlpt = 5), goal(2, "JLPT N4", "2027-12-05", 1, 4), goal(3, "JLPT N3", "2028-07-02", 2, 3), goal(4, "Iceland", "2028-10-01", 3, kind = GoalKind.PLACE), goal(5, "Good health", null),
        goal(6, "books", null, kind = GoalKind.BOOKS, year = 2026, target = 12), goal(7, "water", null, kind = GoalKind.WATER, year = 2026), goal(8, "sleep", null, kind = GoalKind.SLEEP, year = 2026), goal(9, "weight", null, kind = GoalKind.WEIGHT, year = 2026, direction = "down"))
    private fun link(goal: Int, kind: String, item: String?, t: Tracker? = null) = GoalLink("l$goal$item$t", id(goal), kind, item, t)
    private val links = listOf(link(1, "habit", "vocab"), link(1, "habit", "kanji"), link(1, "habit", "minna"), link(1, "habit", "listen"), link(1, "task", "t1"), link(1, "task", "t2"),
        link(5, "habit", "gym"), link(5, "tracker", null, Tracker.WATER), link(5, "tracker", null, Tracker.SLEEP), link(5, "tracker", null, Tracker.FOOD))

    val life = LifeRows(
        mapOf(Tracker.WATER to listOf(Target(first, 2500)), Tracker.FOOD to listOf(Target(first, 2200)), Tracker.SLEEP to listOf(Target(first, 450)), Tracker.MONEY to listOf(Target(first, 1_200_000)), Tracker.READING to listOf(Target(first, 20))),
        drinks, nights, meals, shelf.map { it.first } + desk + pile, reads, pages, categories, spends, goals, links, listOf(WeighIn(id(9), "start", LocalDate.of(2026, 1, 1), 70_000)), TrackerPrefs(), friends, shares, payments,
    )
    val habits = listOf(HabitRow("vocab", "Vocab", HabitKind.COUNT, 35, LocalTime.of(7, 0), null, 0, 5, "words"), HabitRow("kanji", "Kanji", HabitKind.COUNT, 10, null, null, 1, 1, "kanji"), HabitRow("minna", "Minna no Nihongo", HabitKind.YES_NO, 1, null, null, 2),
        HabitRow("listen", "Listening", HabitKind.YES_NO, 1, null, null, 3), HabitRow("gym", "Gym", HabitKind.YES_NO, 1, LocalTime.of(18, 0), null, 4), HabitRow("read", "Read before bed", HabitKind.YES_NO, 1, null, null, 5))
    private val logs = habits.flatMap { h -> days.filter { it < today && r.nextInt(10) < 8 || it == today && h.id in listOf("vocab", "minna") }.map { LogRow(h.id, it, h.target) } }
    private val tasks = listOf(TaskRow("t1", null, "Send the exam form", LocalDate.of(2027, 3, 12), null, null, 1), TaskRow("t2", null, "Buy a mock test book", null, null, null, 2), TaskRow("t3", null, "Call the dentist", today, null, null, 3), TaskRow("t4", null, "Pay the electricity bill", today.plusDays(2), null, null, 4))
    /** "Read before bed" rests since two days ago, until it is switched on. */
    private val schedules = habits.map { ScheduleRow(it.id, first, Recurrence.DAILY, emptySet(), it.target) } + ScheduleRow("read", today.minusDays(2), Recurrence.PAUSED, emptySet()) + ScheduleRow("read", app.loopdo.shared.habit.PAUSE_WITHOUT_END.plusDays(1), Recurrence.DAILY, emptySet())
    val habitsData get() = app.loopdo.client.habits.HabitsData(today, habits, schedules, logs)
    val input get() = app.loopdo.shared.stats.WeekInput(
        habits.map { h -> app.loopdo.shared.stats.StatHabit(app.loopdo.shared.habit.Habit(h.id, h.kind, h.target, listOf(app.loopdo.shared.habit.HabitSchedule(first, Recurrence.DAILY, emptySet()))), h.title, h.sortOrder) },
        logs.groupBy({ it.habitId }) { app.loopdo.shared.habit.HabitLog(it.date, it.count) }, emptyList(), emptySet(),
    )
    fun ui(rows: LifeRows = life): LifeUi {
        val t = TodayRows(listOf(DaySettingsVersion(Instant.parse("2020-01-01T00:00:00Z"), DaySettings(zone, LocalTime.of(4, 0)), null)), first.atStartOfDay(zone).toInstant(), habits, schedules, logs, tasks, emptyList(), emptySet(), emptySet())
        val l = Life(rows, today, zone, LocalTime.of(20, 0))
        return LifeUi(l, Goals(l, t, t.toModel(today.atTime(20, 40).atZone(zone).toInstant())!!.first))
    }
    /** Hands that do nothing. */
    val hands: LifeHands = Proxy.newProxyInstance(LifeHands::class.java.classLoader, arrayOf(LifeHands::class.java)) { _, _, _ -> null } as LifeHands
}
