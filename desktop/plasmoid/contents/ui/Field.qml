import QtQuick
/** A sunken field to type in. */
Item {
    id: f
    property alias text: input.text
    property alias input: input
    property string hint: ""
    property string before: ""
    property string after: ""
    property bool big: false
    property alias validator: input.validator
    signal enter()
    implicitHeight: big ? 66 : 48
    Skin { anchors.fill: parent; kind: "well"; r: 16 }
    Say { id: b; visible: text !== ""; text: f.before; anchors { left: parent.left; leftMargin: 16; verticalCenter: parent.verticalCenter } color: "#c3c8d6"; font.pixelSize: f.big ? 22 : 14 }
    Say { id: a; visible: text !== ""; text: f.after; anchors { right: parent.right; rightMargin: 16; verticalCenter: parent.verticalCenter } color: "#c3c8d6"; font.pixelSize: 14 }
    TextInput { id: input; anchors { left: b.visible ? b.right : parent.left; right: a.visible ? a.left : parent.right; leftMargin: b.visible ? 9 : 16; rightMargin: 14; top: parent.top; bottom: parent.bottom }
        verticalAlignment: TextInput.AlignVCenter; clip: true; color: "#f4f6fd"; font { family: "JetBrains Mono"; pixelSize: f.big ? 30 : 15; weight: f.big ? Font.Bold : Font.Normal } selectByMouse: true; selectionColor: "#5b84ff"; activeFocusOnTab: true; maximumLength: f.big ? 12 : 2000
        Accessible.name: f.hint; onAccepted: f.enter()
        Say { visible: !input.text && !input.preeditText; anchors.fill: parent; text: f.hint; color: "#c3c8d6"; font: input.font; opacity: f.big ? .4 : 1 } }
}
