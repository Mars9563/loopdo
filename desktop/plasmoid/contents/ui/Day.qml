import QtQuick
import QtQuick.Effects
import "skin.js" as S
/** The day as light: a hump for every thing done, the usual day in gray behind, a white line where now is. */
Item {
    id: d
    property var day: ({})
    readonly property var marks: day.marks || []
    property string read: ""
    /** What was there before the newest log: only that one rises. */
    property var was: ({})
    property var shown: []
    property real rise: 1
    /** Right after the start things are simply there. */
    property bool warm: false
    Timer { interval: 1500; running: d.marks.length > 0; onTriggered: d.warm = true }
    clip: true
    function key(l) { return JSON.stringify(l) }
    onMarksChanged: {
        if (key(marks) === key(shown)) return;
        const w = {}; shown.forEach((m) => w[m.id] = m.s); const first = shown.length === 0; was = w; shown = marks;
        if (first) { rise = 1; paint() } else up.restart();
    }
    function paint() { sharp.requestPaint() }
    onRiseChanged: paint()
    SpringAnimation { id: up; target: d; property: "rise"; from: 0; to: 1; spring: 3.2; damping: .22; epsilon: .004 }
    readonly property string backKey: JSON.stringify([day.usual, day.hours])
    onBackKeyChanged: back.requestPaint()
    function draw(g, w, h) {
        g.reset(); g.globalCompositeOperation = "qt-screen"; const Y = (a) => h - a * (h - 20);
        shown.forEach((m) => { const o = was[m.id] === undefined ? 0 : was[m.id]; S.hump(g, w, Y, h, m, Math.max(0, Math.min(1.1, rise === 1 ? m.s : o + (m.s - o) * rise))) });
    }
    Canvas { id: back; anchors.fill: parent; z: -2; onPaint: S.usual(getContext("2d"), width, height, d.day) }
    Canvas { id: sharp; anchors.fill: parent; onPaint: d.draw(getContext("2d"), width, height) }
    MultiEffect { source: sharp; anchors.fill: parent; z: -1; opacity: .6; blurEnabled: true; blur: 1; blurMax: 40; autoPaddingEnabled: false }
    Repeater { model: (d.day.hours || []).length
        Say { required property int index; readonly property var q: (d.day.hours || [])[index] || ({ at: 0, h: "" }); text: q.h; x: q.at * d.width - width / 2; y: 1; font.pixelSize: 10; color: Qt.rgba(.76, .8, .9, .9) } }
    Rectangle { x: now.x; y: 14; width: d.width - x; height: d.height - 14; bottomRightRadius: 21; color: Qt.rgba(.03, .035, .05, .5) }
    Item { id: now; visible: d.day.now !== undefined; x: (d.day.now || 0) * d.width; y: 14; height: d.height - 14; Behavior on x { enabled: d.warm; NumberAnimation { duration: 600 } }
        Rectangle { x: -4; width: 8; height: parent.height; color: "#cfdcff"; opacity: .12 } Rectangle { x: -2; width: 4; height: parent.height; color: "#cfdcff"; opacity: .25 }
        Rectangle { x: -.75; width: 1.5; height: parent.height; color: "white" } Rectangle { x: -3; y: -3; width: 6; height: 6; radius: 3; color: "white" } }
    HoverHandler { onPointChanged: { const t = point.position.x / d.width; let b = null; d.marks.forEach((m) => { if (m.words && Math.abs(m.at - t) < .03 && (!b || Math.abs(m.at - t) < Math.abs(b.at - t))) b = m }); d.read = b ? b.words : "" } onHoveredChanged: if (!hovered) d.read = "" }
}
