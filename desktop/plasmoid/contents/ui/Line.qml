import QtQuick
import QtQuick.Layouts
/** A task: its lamp, its name, when it is due. */
Item {
    id: l
    property var t: ({})
    property bool first: false
    signal tick()
    signal open()
    width: parent ? parent.width : 0; height: Math.max(46, row.implicitHeight + 12)
    Rectangle { visible: !l.first; width: parent.width; height: 1; color: Qt.rgba(1, 1, 1, .11) }
    RowLayout {
        id: row; anchors.fill: parent; spacing: 11
        Item {
            implicitWidth: 25; implicitHeight: 25
            Ico { visible: !!l.t.series; anchors.centerIn: parent; name: "repeat"; size: 17; color: "#a0a5b4" }
            Rectangle { visible: !l.t.series; anchors.fill: parent; radius: 13; color: "#000"; border.color: Qt.rgba(1, 1, 1, .1); border.width: 1
                Rectangle { anchors.centerIn: parent; width: 21; height: 21; radius: 11; opacity: .35; color: lamp.color; visible: !!(l.t.done || l.t.late) }
                Rectangle { id: lamp; anchors.centerIn: parent; width: 13; height: 13; radius: 7; color: l.t.done ? "#5fd394" : l.t.late ? "#c8443a" : box.containsMouse ? "#4a4e5c" : "#1d1f26"; Behavior on color { ColorAnimation { duration: 160 } } } }
        }
        Rectangle { visible: !!l.t.focus; implicitWidth: 7; implicitHeight: 7; radius: 4; color: "#c3d2f2"; Layout.rightMargin: -4 }
        Say { Layout.fillWidth: true; text: l.t.title || ""; wrapMode: Text.Wrap; maximumLineCount: 2; font.weight: Font.Medium; color: l.t.done ? "#b3b8c6" : words.containsMouse ? "#ffffff" : "#e3e6ee" }
        Say { Layout.maximumWidth: l.width * .48; text: l.t.meta || ""; font.pixelSize: 13; horizontalAlignment: Text.AlignRight; wrapMode: Text.Wrap; maximumLineCount: 2; color: l.t.late ? "#ffaca1" : "#c3c8d6" }
    }
    Tap { id: words; anchors { fill: parent; leftMargin: 38 } name: "Open " + (l.t.title || ""); onClicked: l.open() }
    Tap { id: box; width: 38; height: parent.height; enabled: !l.t.series; name: (l.t.done ? "Not done: " : "Done: ") + (l.t.title || ""); onClicked: (m) => m && m.button === Qt.RightButton ? l.open() : l.tick() }
}
