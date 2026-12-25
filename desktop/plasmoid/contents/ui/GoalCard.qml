import QtQuick
import "skin.js" as S
/** A goal, or a chain of them. */
Item {
    id: g
    property var c: ({})
    signal open()
    readonly property bool chain: c.kind === "chain"
    readonly property string look: JSON.stringify([c.parts, c.stops, c.face])
    width: parent ? parent.width : 0; height: chain ? Math.round(58 + width * 104 / 344) : Math.max(136, words.height + 32)
    Skin { anchors.fill: parent; anchors.margins: -6; kind: "pad"; r: 19 }
    // a chain
    Say { visible: g.chain; anchors { left: parent.left; top: parent.top; right: when.left; leftMargin: 16; topMargin: 18; rightMargin: 10 } text: g.c.title || ""; font.weight: Font.Bold }
    Row { id: when; visible: g.chain; anchors { right: parent.right; top: parent.top; rightMargin: 16; topMargin: 13 }
        Say { id: big; visible: !!g.c.big; text: g.c.big || ""; font { pixelSize: 20; weight: Font.Bold; letterSpacing: -.8 } color: "#ffe9a8" }
        Say { text: g.c.rest || ""; textFormat: Text.PlainText; font { pixelSize: 13; weight: g.c.due ? Font.DemiBold : Font.Normal } color: g.c.due ? "#f0c274" : "#c3c8d6"; height: 27; topPadding: 3 } }
    Item { visible: g.chain; id: rail; anchors { left: parent.left; right: parent.right; top: parent.top; leftMargin: 6; rightMargin: 6; topMargin: 48 } height: width * 104 / 344; readonly property real k: width / 344
        Canvas { id: line; anchors.fill: parent; onPaint: if (g.chain) S.chain(getContext("2d"), width, g.c); onWidthChanged: requestPaint() }
        Repeater { model: g.chain ? (g.c.stops || []).length : 0
            Item { required property int index; readonly property var q: (g.c.stops || [])[index] || ({}); x: (34 + index * 276 / Math.max(1, (g.c.stops || []).length - 1)) * rail.k
                Say { visible: q.face !== "place"; text: q.short || ""; x: -width / 2; y: 48 * rail.k - height / 2; font { pixelSize: (q.face === "now" ? 14 : 11) * rail.k; weight: Font.ExtraBold; letterSpacing: -.5 } color: q.face === "later" ? "#9da2b2" : "#ffffff" }
                Say { text: q.under || ""; x: -width / 2; y: 86 * rail.k; font { pixelSize: 12; weight: Font.Medium } color: "#b6bccd" } } } }
    // one goal
    Canvas { id: disc; visible: !g.chain; x: 16; width: 104; height: 104; anchors.verticalCenter: parent.verticalCenter; onPaint: if (!g.chain) S.goal(getContext("2d"), width, { face: g.c.face, parts: g.c.parts || [] })
        Say { anchors.centerIn: parent; text: g.c.letters || ""; font { pixelSize: g.c.face === "place" ? 12 : 17; weight: Font.ExtraBold; letterSpacing: -.8 } color: g.c.face === "place" ? "#2b0610" : "#ffffff" } }
    Column { id: words; visible: !g.chain; anchors { left: disc.right; right: parent.right; leftMargin: 16; rightMargin: 14; verticalCenter: parent.verticalCenter } spacing: 2
        Say { width: parent.width; text: g.chain ? "" : g.c.title || ""; font { pixelSize: 17; weight: Font.Bold } wrapMode: Text.Wrap; maximumLineCount: 2 }
        Say { text: g.c.sub || ""; font.pixelSize: 13; color: g.c.due ? "#f0c274" : "#c3c8d6" }
        Say { visible: text !== ""; text: g.chain ? "" : g.c.none || ""; font.pixelSize: 13; color: "#c3c8d6" }
        Flow { width: parent.width; topPadding: 5; spacing: 3
            Repeater { model: g.chain ? 0 : (g.c.fed || []).length
                Row { required property int index; readonly property var f: (g.c.fed || [])[index] || ({ c: "#fff" }); spacing: 6; rightPadding: 11
                    Rectangle { width: 8; height: 8; radius: 4; color: f.c; anchors.verticalCenter: parent.verticalCenter } Say { text: f.name || ""; font.pixelSize: 13 } } } } }
    onLookChanged: { line.requestPaint(); disc.requestPaint() }
    Tap { anchors.fill: parent; name: "Open " + (g.c.title || ""); onClicked: g.open() }
}
