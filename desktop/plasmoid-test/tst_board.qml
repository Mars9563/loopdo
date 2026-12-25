import QtQuick
import QtTest
import "../plasmoid/contents/ui"

/** Presses the widget as a hand would, and checks what it asks the app to do. Run: ./run.sh */
Item {
    id: root; width: 2016; height: 1008
    component App: QtObject {
        property var s: ({ state: "closed" }); property bool alive: true; readonly property bool ok: s.state === "ok"; property var said: []; property int marks: 0; property int started: 0
        function act(w, a) { said.push([w, a || {}]) }
        function send(w, a) { const m = "m" + (++marks); act(w, Object.assign({ mark: m }, a)); return m }
        function start() { started++ }
    }
    App { id: app }
    Board { id: board; anchors.fill: parent; link: app }

    TestCase {
        name: "Board"; when: windowShown
        property var day
        function find(p, name, i) { let n = 0; const go = (o) => { if (o.visible === false) return null; if (o.name === name && o.clicked !== undefined && o.width && n++ === (i || 0)) return o; for (const c of o.children || []) { const r = go(c); if (r) return r } return null }; return go(p || board) }
        function text(t, p) { const go = (o) => { if (o.visible === false || o.opacity === 0) return null; if (o.text === t && o.font) return o; for (const c of o.children || []) { const r = go(c); if (r) return r } return null }; return go(p || board) }
        function tap(name, i, button) { const o = find(board, name, i); verify(o, "there is: " + name); const p = o.mapToItem(board, o.width / 2, o.height / 2); mouseClick(board, p.x, p.y, button || Qt.LeftButton); wait(20) }
        function last() { return app.said.length ? app.said[app.said.length - 1] : null }
        function did(w, a) { const l = last(); verify(l, "something was asked"); compare(l[0], w); for (const k in a) compare(l[1][k], a[k], w + "." + k) }
        function set(change) { const s = JSON.parse(JSON.stringify(day)); if (change) change(s); app.s = s; wait(30) }
        function type(t) { for (const c of t) keyClick(c) }

        function initTestCase() { const r = new XMLHttpRequest(); r.open("GET", Qt.resolvedUrl("../build/widget/sample.json"), false); r.send(); day = JSON.parse(r.responseText); verify(day.state === "ok") }
        function init() { app.said = []; app.alive = true; set(); app.said = [] }

        function test_presses() {
            tap("Vocab, 35 of 35"); did("habit", { id: "vocab" })
            tap("Vocab, 35 of 35", 0, Qt.RightButton); did("open", { place: "habit:vocab" })
            tap("Drink +250 ml"); did("pour")
            tap("Done: Call the dentist"); did("task", { id: "t3" })
            tap("Open Call the dentist"); did("open", { place: "task:t3" })
            tap("Done: Call the dentist", 0, Qt.RightButton); did("open", { place: "task:t3" })
            tap("Mood: Awful"); did("mood", { mood: "1" })
            tap("Open Iceland, step by step"); verify(last()[1].place.startsWith("goal:"))
            for (const b of ["Habits", "Tasks", "Goals", "Journal"]) { tap("Open " + b); did("open", { place: b.toLowerCase() }) }
            tap("Open today"); did("open", { place: "today" })
            tap("Slept 7h 32m"); did("open", { place: "sleep" })
        }
        function test_add_task() {
            tap("Add a task"); type("Buy milk"); tap("Tomorrow"); const before = app.said.length; keyClick(Qt.Key_Tab)
            tap("Add"); did("add", { title: "Buy milk", due: day.tasks.days[1].date, list: "" }); compare(app.said.length, before + 1)
            verify(text("New task"), "the card waits until it is stored")
            tap("Add"); compare(app.said.length, before + 1, "a second press adds nothing")
            const m = last()[1].mark; set((s) => s.saved = m); tryVerify(() => !text("New task"), 1000)
        }
        function test_escape_and_veil_close_without_a_word() {
            tap("Add a task"); type("x"); keyClick(Qt.Key_Escape); tryVerify(() => !text("New task"), 1000)
            tap("Add a task"); mouseClick(board, 40, 990); tryVerify(() => !text("New task"), 1000); compare(app.said.length, 0)
            tap("Add a task"); mouseClick(board, 1008, 380); compare(app.said.length, 0, "a press on the card goes nowhere else")
            keyClick(Qt.Key_Escape)
        }
        function test_food() {
            tap("Log food"); type("420"); tap("+100"); tap("Morning"); tap("Log it"); did("eat", { kcal: "520", part: "0", what: "" }); keyClick(Qt.Key_Escape)
        }
        function test_pages() {
            const read = day.trackers.find((t) => t.key === "reading"); tap(read.say); tap("+10"); tap("+5"); tap("Log it"); did("read", { book: read.book, pages: "15" }); set((s) => s.saved = last()[1].mark)
            tap(read.say); tap("Page I'm on"); type(String(read.at + 7)); tap("Log it"); did("read", { pages: "7" }); set((s) => s.saved = last()[1].mark)
            // Not back, and never past the last page with the keys.
            tap(read.say); tap("Page I'm on"); type(String(read.at)); app.said = []; tap("Log it"); compare(app.said.length, 0); keyClick(Qt.Key_Escape)
        }
        function test_spend() {
            const m = day.trackers.find((t) => t.key === "money"); tap(m.say); type(m.cents ? "12.50" : "12"); if (m.categories.length) { tap(m.categories[m.categories.length - 1].name, 0); tap("Add"); did("spend", { amount: m.cents ? "12.50" : "12", category: m.categories[m.categories.length - 1].id }) }
            keyClick(Qt.Key_Escape)
        }
        function test_line_is_kept_until_stored() {
            const j = text("What's happening?"); const p = j.mapToItem(board, 60, 10); mouseClick(board, p.x, p.y); type("Hello"); keyClick(Qt.Key_Return); did("line", { text: "Hello" }); const m = last()[1].mark
            keyClick(Qt.Key_Return); compare(app.said.length, 1, "not twice")
            set((s) => s.said = { id: "3", text: "that didn't work", bad: true, undo: false }); verify(text("Hello"), "the words stay"); keyClick(Qt.Key_Return); compare(app.said.length, 2)
            const n = last()[1].mark; set((s) => s.saved = n); verify(!text("Hello"))
            app.alive = false; mouseClick(board, p.x, p.y); type("Kept"); keyClick(Qt.Key_Return); compare(app.said.length, 2); verify(text("Kept")); app.alive = true
        }
        function test_lines_only_when_asked() {
            verify(text("3 lines and 1 photo today, hidden")); verify(!text("Slow start, good coffee.")); tap("Show the lines"); did("lines", { on: "true" })
            set((s) => { s.journal.open = true; s.journal.lines = [{ time: "09:19", text: "Slow start, good coffee." }] }); verify(text("Slow start, good coffee.")); tap("Hide the lines"); did("lines", { on: "false" })
        }
        function test_message_and_undo() {
            set((s) => s.said = { id: "5", text: "250 ml in, 1.15 L to go", undo: true, bad: false }); tryVerify(() => text("250 ml in, 1.15 L to go"), 1000); wait(300); tap("Undo"); did("undo", { id: "5" })
        }
        function test_without_a_day() {
            app.alive = false; app.s = { state: "closed" }; wait(30); verify(text("loopdo_ isn't running.")); tap("Start it"); compare(app.started, 1)
            app.alive = true; app.s = { state: "out" }; wait(30); verify(text("You are signed out.")); tap("Open loopdo_"); did("open", { place: "" }); verify(!text("Habits"))
        }
        function test_few_and_many() {
            set((s) => { s.trackers = [s.trackers[0], s.trackers[3]]; s.habits.items = []; s.goals = { note: "", chains: [], years: [] }; s.tasks = { note: "", late: [], today: [], soon: [], lists: [], days: s.tasks.days, more: 0 }; s.journal = { note: "", any: false, open: false } })
            for (const t of ["No habits due today.", "Nothing due today.", "Nothing yet today."]) verify(text(t), t)
            set((s) => { const h = s.habits.items[0]; s.habits.items = Array.from({ length: 14 }, (_, i) => Object.assign({}, h, { id: "h" + i, title: "Habit " + i })) }); verify(text("Habit 13"))
            set((s) => s.trackers = []); verify(text("Habits")); compare(board.height, 1008)
        }
    }
}
