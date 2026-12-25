import QtQuick
import "skin.js" as S
/** A habit as a key of glass: the slider for yes or no, the knob for a count. */
Item {
    id: p
    property var h: ({ hue: ["#25c5ea", "#3f7dff"] })
    readonly property color c: h.hue ? h.hue[0] : "#25c5ea"
    signal press()
    signal open()
    scale: tap.pressed ? .985 : 1; Behavior on scale { NumberAnimation { duration: 90 } }
    Skin { anchors.fill: parent; anchors.margins: -6; kind: "pad"; r: 19; done: !!p.h.done; c1: p.c }
    Skin { anchors.fill: parent; anchors.margins: -6; kind: "pad"; r: 19; opacity: tap.containsMouse && !tap.pressed ? .35 : 0; visible: opacity > 0; Behavior on opacity { NumberAnimation { duration: 120 } } }
    Column {
        anchors { left: parent.left; right: parent.right; top: parent.top; leftMargin: 18; rightMargin: 14; topMargin: 12 } spacing: 1
        Row { spacing: 8; width: parent.width
            Rectangle { visible: !!p.h.focus; width: 7; height: 7; radius: 4; color: p.c; anchors.verticalCenter: parent.verticalCenter }
            Say { text: p.h.title || ""; width: Math.min(implicitWidth, parent.width - (p.h.focus ? 15 : 0)); font { pixelSize: 17; weight: Font.Bold } color: p.h.done ? "#ffffff" : "#e3e6ee" } }
        Say { text: p.h.meta || ""; width: parent.width; font.pixelSize: 13; color: "#c3c8d6" }
    }
    Row { visible: !!p.h.counts; anchors { left: parent.left; bottom: parent.bottom; leftMargin: 18; bottomMargin: 13 }
        Say { id: n; text: p.h.n ?? ""; font { pixelSize: 30; weight: Font.Bold; letterSpacing: -1.8 } color: p.h.done ? "#ffffff" : S.mix(p.c, "#fff", .65) }
        Say { text: "/" + (p.h.of ?? ""); font.pixelSize: 14; color: "#c3c8d6"; anchors.baseline: n.baseline } }
    Loader { active: !!p.h.counts; anchors { right: parent.right; bottom: parent.bottom; rightMargin: 9; bottomMargin: 7 }
        sourceComponent: Canvas { width: 66; height: 66; property real share: p.h.share || 0; property color c: p.c; Behavior on share { NumberAnimation { duration: 480; easing.type: Easing.OutBack } } onShareChanged: requestPaint(); onCChanged: requestPaint(); onPaint: S.knob(getContext("2d"), width, share, c) } }
    Loader { active: !p.h.counts; anchors { right: parent.right; bottom: parent.bottom; rightMargin: 16; bottomMargin: 13 } sourceComponent: Slide { on: !!p.h.done; c: p.c } }
    Rectangle { visible: tap.activeFocus; anchors.fill: parent; radius: 22; color: "transparent"; border.color: "#a9b3cf"; border.width: 2 }
    Tap { id: tap; anchors.fill: parent; name: (p.h.title || "") + (p.h.counts ? ", " + p.h.n + " of " + p.h.of : p.h.done ? ", done" : ", not done"); onClicked: (m) => m && m.button === Qt.RightButton ? p.open() : p.press() }
}
