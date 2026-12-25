import QtQuick
import QtQuick.Layouts
/** One of the four dark bays: a title, what stands at its right, and what it holds. */
Item {
    id: b
    property string title: ""
    property string note: ""
    default property alias content: body.data
    property alias keys: keyRow.data
    signal open()
    Layout.fillWidth: true; Layout.fillHeight: true; Layout.minimumWidth: 0
    Skin { anchors.fill: parent; kind: "bay"; r: 22 }
    ColumnLayout {
        id: body; anchors { fill: parent; leftMargin: 20; rightMargin: 20; topMargin: 17 } spacing: 5
        RowLayout {
            Layout.fillWidth: true; Layout.preferredHeight: 40; spacing: 14
            Say { text: b.title; font { pixelSize: 17; weight: Font.Bold } color: h.containsMouse ? "#ffffff" : "#dcdfe8"; Tap { id: h; anchors.fill: parent; anchors.margins: -6; name: "Open " + b.title; onClicked: b.open() } }
            Item { Layout.fillWidth: true }
            Say { text: b.note; color: "#c3c8d6"; font.pixelSize: 14 }
            Row { id: keyRow; spacing: 12; visible: children.length > 0 }
        }
    }
}
