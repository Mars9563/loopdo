import QtQuick
import org.kde.plasma.workspace.dbus as DBus

/** The way to the running loopdo_ app. It works everything out; here is only what it said last, and what was pressed. */
QtObject {
    id: link
    /** "closed" = the app isn't running. */
    property var s: ({ state: "closed" })
    readonly property bool alive: watcher.registered
    readonly property bool ok: s.state === "ok"
    property int marks: 0

    function call(member, args, done, failed) {
        const m = { service: "app.loopdo.Desktop", path: "/Widget", iface: "app.loopdo.Widget", member: member, arguments: args.map((a) => new DBus.string(a)) };
        if (args.length) m.signature = "(" + "s".repeat(args.length) + ")";
        DBus.SessionBus.asyncCall(m, (r) => done && done(r.value), (e) => failed && failed(e));
    }
    function take(json) { try { link.s = JSON.parse(json) } catch (e) { console.warn("loopdo_ widget: unreadable state", e) } }
    function act(what, about) { if (alive) call("Do", [what, JSON.stringify(about || {})]) }
    /** A press whose words are kept until they are stored: [s.saved] then is the answer's mark. */
    function send(what, about) { const m = Date.now() + "-" + (++marks); act(what, Object.assign({ mark: m }, about)); return m }
    /** The bus starts the app when it isn't running. */
    function start() { s = { state: "wait" }; call("State", [], take, () => { link.s = { state: "failed" } }) }
    function meet() { if (watcher.registered) { act("lines", { on: "false" }); call("State", [], take) } else s = { state: young.running ? "wait" : "closed" } }

    /** Right after login the app is still starting too: no word about it yet. */
    readonly property Timer young: Timer { interval: 12000; running: true; onTriggered: if (!link.alive) link.meet() }
    readonly property DBus.DBusServiceWatcher watcher: DBus.DBusServiceWatcher { busType: DBus.BusType.Session; watchedService: "app.loopdo.Desktop"; onRegisteredChanged: link.meet() }
    readonly property DBus.SignalWatcher ear: DBus.SignalWatcher {
        busType: DBus.BusType.Session; service: "app.loopdo.Desktop"; path: "/Widget"; iface: "app.loopdo.Widget"
        function dbusChanged(state) { link.take(state) }
    }
    Component.onCompleted: meet()
}
