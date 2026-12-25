import QtQuick
import QtQuick.Layouts
import "skin.js" as S
/** Today's journal. What you wrote stays hidden until you ask for it. */
Bay {
    id: j
    property var s: ({})
    property var link
    property string clock: ""
    property string mark: ""
    readonly property var lines: s.lines || []
    readonly property var lights: ["#4a55e0", "#a04bdc", "#f0508a", "#ff9445", "#ffe066"]
    readonly property var names: ["Awful", "Low", "Okay", "Good", "Great"]
    title: "Journal"; note: s.note || ""
    keys: Metal { visible: !!j.s.any; height: 34; icon: j.s.open ? "shut" : "eye"; text: j.s.open ? "Hide" : "Show"; px: 13; name: j.s.open ? "Hide the lines" : "Show the lines"; onPress: j.link.act("lines", { on: j.s.open ? "false" : "true" }) }
    onOpen: link.act("open", { place: "journal" })
    function save() { const t = field.text.trim(); if (!t || mark) return; if (!link.alive) return; mark = link.send("line", { text: t }) }
    Connections { target: j.link; function onSChanged() { if (j.mark && j.link.s.saved === j.mark) { j.mark = ""; field.text = ""; scroll.toEnd() } else if (j.mark && j.link.s.said && j.link.s.said.bad) j.mark = "" } }
    Row { id: moods; Layout.fillWidth: true; Layout.topMargin: 2; Layout.bottomMargin: 8; spacing: Math.max(2, (width - 230) / 4)
        Repeater { model: 5
            Item { id: m; required property int index; readonly property bool sel: j.s.mood === index + 1; width: 46; height: 46
                Skin { width: 46; height: 46; anchors.centerIn: parent; kind: "disc"; on: m.sel; c1: j.lights[m.index]; scale: tap.pressed ? .94 : 1 }
                Ico { anchors.centerIn: parent; name: "m" + (m.index + 1); size: 22; color: m.sel ? S.mix(j.lights[m.index], "#fff", .7) : tap.containsMouse ? "#ffffff" : "#b9bdcb" }
                Tap { id: tap; width: 46; height: 46; anchors.centerIn: parent; name: "Mood: " + j.names[m.index] + (m.sel ? ", chosen" : ""); onClicked: j.link.act("mood", { mood: String(m.index + 1) }) } } } }
    Item { Layout.fillWidth: true; Layout.fillHeight: true
        Column { visible: !j.s.open; anchors.centerIn: parent; width: parent.width; spacing: 6
            Ico { visible: !!j.s.any; name: "shut"; size: 26; color: "#a0a5b4"; anchors.horizontalCenter: parent.horizontalCenter }
            Say { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.Wrap; maximumLineCount: 3; font.pixelSize: 14; color: "#c3c8d6"; text: !j.s.any ? "Nothing yet today." : j.s.locked ? "Locked. Show asks for your pin in the app." : (j.s.hidden || "") + " today, hidden" } }
        Scroll { id: scroll; anchors.fill: parent; visible: !!j.s.open; spacing: 9
            Repeater { model: j.lines.length
                Item { id: ln; required property int index; readonly property var l: j.lines[index] || ({}); width: parent.width; height: l.photo !== undefined ? 92 : words.height
                    Say { text: ln.l.time || ""; font.pixelSize: 14; color: "#c3c8d6"; height: 23 }
                    Say { id: words; visible: ln.l.photo === undefined; x: 56; width: parent.width - 56; text: ln.l.text || ""; wrapMode: Text.Wrap; elide: Text.ElideNone; lineHeight: 23; lineHeightMode: Text.FixedHeight }
                    Rectangle { visible: ln.l.photo !== undefined; x: 56; width: 124; height: 92; radius: 9; color: "#0a0b10"; border.color: Qt.rgba(1, 1, 1, .12); clip: true
                        Image { anchors { fill: parent; margins: 1 } source: ln.l.photo ? "file://" + ln.l.photo : ""; fillMode: Image.PreserveAspectCrop; asynchronous: true; sourceSize.width: 260 } Say { visible: !ln.l.photo; anchors.centerIn: parent; text: "Photo"; color: "#a0a5b4"; font.pixelSize: 13 } } } } } }
    Field { id: field; Layout.fillWidth: true; Layout.topMargin: 8; Layout.bottomMargin: 18; hint: "What's happening?"; before: j.clock; after: "        "; onEnter: j.save()
        Metal { anchors { right: parent.right; rightMargin: 2; verticalCenter: parent.verticalCenter } flat: true; text: "Save"; enabled: field.text.trim() !== ""; onPress: j.save() } }
}
