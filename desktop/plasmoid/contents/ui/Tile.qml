import QtQuick
import QtQuick.Layouts
import "skin.js" as S
/** One thing you track: a lit screen that opens its page, and the plus that writes something down. */
Item {
    id: tile
    property var t: ({ hue: ["#8d6bff", "#e05cf0"] })
    readonly property color c1: (t.hue || ["#8d6bff"])[0]
    readonly property color c2: (t.hue || ["", "#e05cf0"])[1]
    signal add()
    signal open()
    Skin { anchors.fill: parent; kind: "dish"; r: 22 }
    RowLayout { anchors { fill: parent; margins: 10 } spacing: 8
        Item { Layout.fillWidth: true; Layout.fillHeight: true
            Skin { anchors.fill: parent; anchors.margins: -1; kind: "lcd"; r: 14; c1: tile.c1; c2: tile.c2 }
            Column { anchors { left: parent.left; right: parent.right; top: parent.top; leftMargin: 13; rightMargin: 13; topMargin: 9 } spacing: 1
                Say { text: tile.t.label || ""; font { pixelSize: 14; weight: Font.DemiBold } color: S.mix(tile.c1, "#fff", .55) }
                // "7h 25m": the figures big, their units small.
                Row { id: value; readonly property var bits: ((tile.t.value || "").match(/^\d+[hm]/) ? tile.t.value.match(/\d+|[^\d]+/g) : [tile.t.value || ""])
                    Repeater { model: value.bits; Say { required property string modelData; readonly property bool unit: value.bits.length > 1 && !/\d/.test(modelData); text: modelData; height: 36; width: value.bits.length > 1 ? implicitWidth : Math.min(implicitWidth, tile.width - (tile.t.say ? 102 : 46)); topPadding: unit ? 7 : 0; font { pixelSize: unit ? 19 : 28; weight: unit ? Font.Normal : Font.Bold; letterSpacing: unit ? 0 : -1.4 } fontSizeMode: value.bits.length > 1 ? Text.FixedSize : Text.HorizontalFit; minimumPixelSize: 15; color: S.mix(tile.c1, "#fff", .7) } } }
                Row { visible: !!tile.t.bars; topPadding: 7; spacing: 3; width: parent.width
                    Repeater { model: (tile.t.bars || []).length
                        Item { required property int index; width: (parent.width - 18) / 7; height: 30; readonly property real v: (tile.t.bars || [])[index] || 0
                            Rectangle { anchors.bottom: parent.bottom; width: parent.width; height: parent.v ? Math.max(3, Math.min(1, parent.v) * 30) : 3; opacity: parent.v ? 1 : .35; radius: 2; gradient: Gradient { GradientStop { position: 0; color: tile.c1 } GradientStop { position: 1; color: tile.c2 } } } } } }
                Say { visible: !!tile.t.sub; width: parent.width; topPadding: 5; text: tile.t.sub || ""; font.pixelSize: 13; color: S.mix(tile.c1, "#e4e8f5", .35) }
            }
            Rectangle { visible: tile.t.share !== undefined; anchors { left: parent.left; right: parent.right; bottom: parent.bottom; leftMargin: 13; rightMargin: 13; bottomMargin: 12 } height: 5; radius: 3; color: "#05060a"
                Rectangle { height: 5; radius: 3; width: parent.width * Math.max(.015, tile.t.share || 0); gradient: Gradient { orientation: Gradient.Horizontal; GradientStop { position: 0; color: tile.c2 } GradientStop { position: 1; color: tile.c1 } } Behavior on width { NumberAnimation { duration: 500; easing.type: Easing.OutCubic } } } }
            Row { visible: !!tile.t.parts; anchors { left: parent.left; right: parent.right; bottom: parent.bottom; leftMargin: 13; rightMargin: 13; bottomMargin: 10 } height: 46; spacing: 4
                Repeater { model: (tile.t.parts || []).length
                    Item { required property int index; readonly property var p: (tile.t.parts || [])[index] || ({ share: 0, hue: ["#fff", "#fff"] }); width: (parent.width - 12) / 4; height: 46; clip: true
                        property real tall: Math.max(2.5, p.share * 44); Behavior on tall { NumberAnimation { duration: 500; easing.type: Easing.OutBack } }
                        Rectangle { width: parent.width; height: parent.tall * 2; y: 46 - parent.tall; radius: Math.min(width / 2, height / 2); topLeftRadius: Math.min(width / 2, parent.tall); topRightRadius: topLeftRadius; opacity: parent.p.share ? 1 : .55; gradient: Gradient { GradientStop { position: 0; color: p.hue[0] } GradientStop { position: .5; color: p.hue[1] } } } } } }
            Tap { anchors.fill: parent; name: (tile.t.label || "") + " " + (tile.t.value || ""); onClicked: tile.open() }
        }
        Metal { visible: !!tile.t.say; Layout.preferredWidth: 47; Layout.fillHeight: true; r: 19; icon: "plus"; ink: S.mix(tile.c1, "#fff", .5); name: tile.t.say || ""; onPress: tile.add() }
    }
}
