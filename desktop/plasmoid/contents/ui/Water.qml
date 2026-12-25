import QtQuick
import QtQuick.Layouts
import "skin.js" as S
/** Water: the glass fills as you pour. */
Item {
    id: w
    property var t: ({})
    signal pour()
    signal open()
    property real lvl: 0
    property real amp: 0
    property real stream: 0
    readonly property real goal: t.share || 0
    property bool met: false
    onGoalChanged: { if (met && goal > lvl) { amp = 1; stream = 1 } if (!met) { met = true; lvl = goal; glass.requestPaint() } else run.start() }
    FrameAnimation { id: run; running: false
        onTriggered: { const k = Math.min(3, frameTime * 60), d = w.goal - w.lvl; w.lvl = Math.abs(d) < .002 ? w.goal : w.lvl + d * .045 * k; w.amp = w.amp < .02 ? 0 : w.amp * Math.pow(.975, k); w.stream = Math.max(0, w.stream - .018 * k); glass.requestPaint(); if (w.lvl === w.goal && !w.amp && !w.stream) stop() } }
    Skin { anchors.fill: parent; kind: "dish"; r: 22 }
    RowLayout { anchors { fill: parent; margins: 10 } spacing: 8
        Item { Layout.fillWidth: true; Layout.fillHeight: true
            Canvas { id: glass; x: 16; anchors.verticalCenter: parent.verticalCenter; width: 84; height: 130; onPaint: S.glass(getContext("2d"), width, height, run.elapsedTime * 1000, w.lvl, w.amp, w.stream) }
            Column { anchors { left: glass.right; leftMargin: 22; verticalCenter: parent.verticalCenter }
                Say { text: w.t.value || ""; font { pixelSize: 34; weight: Font.ExtraBold; letterSpacing: -2 } color: "#cfe0ff" } Say { text: w.t.sub || ""; font.pixelSize: 14; color: "#c3c8d6" } }
            Tap { anchors.fill: parent; name: "Water, " + w.t.value + " " + w.t.sub; onClicked: w.open() } }
        Metal { Layout.preferredWidth: 96; Layout.fillHeight: true; r: 22; text: w.t.add || ""; px: 13; ink: "#a9c8ff"; name: "Drink " + text; onPress: w.pour() }
    }
}
