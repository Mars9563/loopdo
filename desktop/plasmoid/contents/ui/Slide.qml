import QtQuick
import "skin.js" as S
/** The slider of a yes or no habit. */
Item {
    id: s
    property bool on: false
    property color c: "#25c5ea"
    property real at: on ? 1 : 0
    Behavior on at { NumberAnimation { duration: 300; easing { type: Easing.OutBack; overshoot: 1.2 } } }
    width: 78; height: 26
    Rectangle { anchors { fill: parent; topMargin: 1; bottomMargin: 1 } radius: 12; border { color: "#000"; width: 1 } gradient: Gradient { GradientStop { position: 0; color: "#08090c" } GradientStop { position: .45; color: "#16171c" } GradientStop { position: 1; color: "#4a4c54" } } }
    Rectangle { anchors { fill: parent; margins: 3.5 } radius: 9.5; color: "#07070a"; clip: true
        Rectangle { x: -30 + 46 * s.at; width: 46; height: parent.height; radius: 9; opacity: Math.min(1, s.at * 1.4); gradient: Gradient { orientation: Gradient.Horizontal; GradientStop { position: 0; color: S.mix(s.c, "#000", .8) } GradientStop { position: .12; color: s.c } GradientStop { position: .4; color: S.mix(s.c, "#fff", .72) } } } }
    Rectangle { x: 32 * s.at - 1; y: 3; width: 48; height: 27; radius: 14; color: Qt.rgba(0, 0, 0, .45) }
    Rectangle {
        x: 32 * s.at; width: 46; height: 26; radius: 13; border { color: Qt.rgba(1, 1, 1, .28); width: 1 }
        gradient: Gradient { GradientStop { position: 0; color: S.mix("#cfd1d7", "#8d8f96", s.at) } GradientStop { position: .5; color: S.mix("#8a8c93", "#606269", s.at) } GradientStop { position: 1; color: S.mix("#5f6169", "#3c3e45", s.at) } }
        Rectangle { anchors { right: parent.right; rightMargin: 5; verticalCenter: parent.verticalCenter } width: 17; height: 17; radius: 9; gradient: Gradient { GradientStop { position: 0; color: Qt.rgba(0, 0, 0, .4) } GradientStop { position: 1; color: Qt.rgba(1, 1, 1, .18) } } }
    }
}
