import QtQuick
import QtQuick.Shapes
/** The app's line icons (look/Icons.kt), drawn in a box of 24. */
Item {
    id: i
    property string name: ""
    property color color: "#a0a5b4"
    property real size: 22
    readonly property var paths: ({
        plus: "M12 5v14M5 12h14", eye: "M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", shut: "M3 9.5s3.5 5 9 5 9-5 9-5M12 14.5v3M6.2 13l-1.7 2.6M17.8 13l1.7 2.6",
        repeat: "M17 3.5 20.5 7 17 10.5M20 7H8a4 4 0 0 0-4 4v1M7 20.5 3.5 17 7 13.5M4 17h12a4 4 0 0 0 4-4v-1", scale: "M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4zM8 11a5.5 5.5 0 0 1 8 0l-2.5 2.5h-3z",
        m1: "M8 16.5q4-4 8 0", m2: "M8.5 15.8q3.5-2 7 0", m3: "M8.5 15.2h7", m4: "M8.5 14.6q3.5 2.4 7 0", m5: "M7.8 13.8q4.2 5 8.4 0", face: "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0M9 9.8v.01M15 9.8v.01" })
    readonly property bool mood: /^m[1-5]$/.test(name)
    implicitWidth: size; implicitHeight: size
    Shape {
        width: 24; height: 24; scale: i.size / 24; transformOrigin: Item.TopLeft; preferredRendererType: Shape.CurveRenderer
        ShapePath { strokeColor: i.color; strokeWidth: 1.9; fillColor: "transparent"; capStyle: ShapePath.RoundCap; joinStyle: ShapePath.RoundJoin; PathSvg { path: (i.mood ? i.paths.face : "") + (i.paths[i.name] || "") } }
    }
}
