import QtQuick
/** A metal key with words or an icon on it. */
Item {
    id: k
    property string text: ""
    property string icon: ""
    property string name: text
    property bool pale: false
    property bool on: false
    property bool flat: false
    property real r: 19
    property int px: 14
    property color light: "#5b84ff"
    property color ink: pale ? "#14151a" : on ? "#f4f6fd" : "#dcdfe8"
    signal press()
    implicitHeight: 38; implicitWidth: row.implicitWidth + 32
    opacity: enabled ? 1 : .45
    Skin { visible: !k.flat; anchors.fill: parent; anchors.margins: -6; kind: "key"; r: k.r; pale: k.pale; on: k.on; c1: k.light; down: tap.pressed }
    Row {
        id: row; anchors.centerIn: parent; spacing: 7; scale: tap.pressed ? .96 : 1; Behavior on scale { NumberAnimation { duration: 90 } }
        Ico { visible: k.icon !== ""; name: k.icon; size: k.text ? 17 : 20; color: k.ink; anchors.verticalCenter: parent.verticalCenter }
        Say { visible: k.text !== ""; text: k.text; color: k.flat && tap.containsMouse ? "#ffffff" : k.ink; font.pixelSize: k.px; font.weight: Font.DemiBold; anchors.verticalCenter: parent.verticalCenter }
    }
    Rectangle { visible: tap.activeFocus; anchors.fill: parent; radius: k.r; color: "transparent"; border.color: "#a9b3cf"; border.width: 2 }
    Tap { id: tap; anchors.fill: parent; name: k.name; onClicked: k.press() }
}
