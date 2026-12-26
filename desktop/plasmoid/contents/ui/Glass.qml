import QtQuick
import QtQuick.Effects
/** The wallpaper behind the widget, softly blurred. Where there is none to be found, a darker plain sheet. */
Item {
    id: g
    property Item wall: null
    property rect at: Qt.rect(0, 0, 1, 1)
    readonly property bool clear: wall !== null && GraphicsInfo.api !== GraphicsInfo.Software
    /** How often it looked and nothing had moved. */
    property int still: 0
    function look() {
        let p = g.parent; while (p && !p.wallpaper) p = p.parent;
        g.wall = p ? p.wallpaper : null; if (!g.wall) { if (g.still < 8) g.still++; return; }
        const a = g.mapToItem(g.wall, 0, 0), b = g.mapToItem(g.wall, g.width, g.height);
        if (Math.abs(a.x - at.x) + Math.abs(a.y - at.y) + Math.abs(b.x - a.x - at.width) + Math.abs(b.y - a.y - at.height) > .5) { g.at = Qt.rect(a.x, a.y, b.x - a.x, b.y - a.y); g.still = 0; } else if (g.still < 8) g.still++;
    }
    // The widget can be moved and the wallpaper changed, and neither is said here. Quick while something moves, else once in 3 s, so it hardly wakes the laptop.
    Timer { interval: g.still < 8 ? 250 : 3000; repeat: true; running: g.visible; triggeredOnStart: true; onTriggered: g.look() }
    onWidthChanged: look(); onHeightChanged: look()
    ShaderEffectSource { id: src; anchors.fill: parent; visible: false; sourceItem: g.clear ? g.wall : null; sourceRect: g.at }
    Skin { id: shape; anchors.fill: parent; kind: "mask"; r: 32; visible: false; layer.enabled: true }
    MultiEffect { anchors.fill: parent; visible: g.clear; source: src; autoPaddingEnabled: false; blurEnabled: true; blur: 1; blurMax: 28; saturation: .3; maskEnabled: true; maskSource: shape; maskThresholdMin: .5; maskSpreadAtMin: 1 }
    Skin { anchors.fill: parent; kind: g.clear ? "sheet" : "plain"; r: 32 }
}
