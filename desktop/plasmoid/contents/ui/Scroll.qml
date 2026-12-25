import QtQuick
import QtQuick.Effects
/** A column that scrolls and fades out at its foot. */
Item {
    id: s
    default property alias content: col.data
    property alias spacing: col.spacing
    function toEnd() { end.restart() }
    Timer { id: end; interval: 60; onTriggered: f.contentY = Math.max(0, f.contentHeight - f.height) }
    Flickable {
        id: f; anchors.fill: parent; anchors.leftMargin: -8; anchors.rightMargin: -8; contentHeight: col.height + 18; clip: true; boundsBehavior: Flickable.StopAtBounds
        layer.enabled: contentHeight > height + 1
        layer.effect: MultiEffect { maskEnabled: true; maskSource: fade; maskThresholdMin: .5; maskSpreadAtMin: 1; autoPaddingEnabled: false }
        Column { id: col; x: 8; width: f.width - 16 }
    }
    Item { id: fade; anchors.fill: f; layer.enabled: true; visible: false
        Rectangle { anchors.fill: parent; gradient: Gradient { GradientStop { position: 0; color: "white" } GradientStop { position: Math.max(0, 1 - 30 / Math.max(31, fade.height)); color: "white" } GradientStop { position: 1; color: f.atYEnd ? "white" : "transparent" } } } }
}
