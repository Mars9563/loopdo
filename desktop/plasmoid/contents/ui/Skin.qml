import QtQuick
import "skin.js" as S
/** One surface. It is painted once and again only when its size or its light changes. */
Canvas {
    id: c
    property string kind: "bay"
    property real r: 22
    property bool done: false
    property bool on: false
    property bool down: false
    property bool pale: false
    property color c1: "#c3d2f2"
    property color c2: "#7d93c9"
    antialiasing: true
    onPaint: S.paint(kind, getContext("2d"), width, height, r, { done: done, on: on, down: down, pale: pale, c: c1, c2: c2 })
    onWidthChanged: requestPaint(); onHeightChanged: requestPaint(); onVisibleChanged: if (visible) requestPaint(); onRChanged: requestPaint()
    onDoneChanged: requestPaint(); onOnChanged: requestPaint(); onDownChanged: requestPaint(); onPaleChanged: requestPaint(); onC1Changed: requestPaint(); onC2Changed: requestPaint(); onKindChanged: requestPaint()
}
