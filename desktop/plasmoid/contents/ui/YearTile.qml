import QtQuick
import "skin.js" as S
/** One of the four goals of the year. */
Item {
    id: tile
    property var g: ({ hue: ["#fff", "#fff"] })
    signal open()
    height: 146
    Skin { anchors.fill: parent; kind: "dish"; r: 19 }
    Skin { anchors.fill: parent; anchors.margins: 6; kind: "lcd"; r: 14; c1: tile.g.hue[0]; c2: tile.g.hue[1] }
    Column { anchors { left: parent.left; right: parent.right; top: parent.top; margins: 18; topMargin: 15 } spacing: 1
        Say { text: tile.g.label || ""; font { pixelSize: 14; weight: Font.DemiBold } color: S.mix(tile.g.hue[0], "#fff", .55) }
        Say { width: parent.width; text: tile.g.value || ""; font { pixelSize: 20; weight: Font.Bold; letterSpacing: -1 } fontSizeMode: Text.HorizontalFit; minimumPixelSize: 13; color: S.mix(tile.g.hue[0], "#fff", .7) }
        Say { width: parent.width; text: tile.g.sub || ""; font.pixelSize: 13; color: S.mix(tile.g.hue[0], "#e4e8f5", .35) } }
    Item { id: foot; anchors { left: parent.left; right: parent.right; bottom: parent.bottom; margins: 18; bottomMargin: 15 } height: 36
        readonly property int books: (tile.g.books || []).length
        readonly property int n: tile.g.kind === "books" ? Math.max(1, Math.min(24, books + (tile.g.places || 0))) : (tile.g.months || []).length
        Repeater { model: foot.n
            Item { required property int index; readonly property real gap: 2.5; width: (foot.width - gap * (foot.n - 1)) / foot.n; height: 34; x: index * (width + gap)
                readonly property var b: (tile.g.books || [])[index]; readonly property real v: (tile.g.months || [])[index] || 0
                Rectangle { visible: tile.g.kind === "books"; anchors.bottom: parent.bottom; width: parent.width; height: 34 * (parent.b ? parent.b.h : .62); topLeftRadius: 1.5; topRightRadius: 1.5; color: parent.b ? parent.b.c : "transparent"; border { width: parent.b ? 0 : 1; color: Qt.rgba(1, 1, 1, .3) } Rectangle { visible: !!parent.parent.b; width: 1; height: parent.height; color: Qt.rgba(1, 1, 1, .25) } }
                Rectangle { visible: tile.g.kind === "water"; anchors.fill: parent; radius: 3; color: "transparent"; border.color: Qt.rgba(.784, .863, 1, .3) }
                Rectangle { visible: tile.g.kind !== "books"; anchors.bottom: parent.bottom; width: parent.width; height: parent.v ? Math.max(2, 34 * parent.v) : 2; opacity: parent.v ? 1 : .3; radius: 2; gradient: Gradient { GradientStop { position: 0; color: tile.g.hue[0] } GradientStop { position: 1; color: tile.g.hue[1] } } } } }
        Rectangle { visible: tile.g.kind === "books"; anchors.bottom: parent.bottom; width: parent.width; height: 2; color: Qt.rgba(1, 1, 1, .35) }
        Ico { visible: tile.g.kind === "weight"; anchors.right: parent.right; name: "scale"; size: 34; color: tile.g.hue[0] } }
    Tap { anchors.fill: parent; name: "Open " + (tile.g.label || ""); onClicked: tile.open() }
}
