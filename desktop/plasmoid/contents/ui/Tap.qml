import QtQuick
/** Something to press. Right click opens the same thing in the app. */
MouseArea {
    id: t
    property string name: ""
    signal more()
    acceptedButtons: Qt.LeftButton | Qt.RightButton
    hoverEnabled: true; cursorShape: Qt.PointingHandCursor; activeFocusOnTab: true
    Accessible.role: Accessible.Button; Accessible.name: name; Accessible.onPressAction: t.clicked(null)
    Keys.onSpacePressed: clicked(null); Keys.onReturnPressed: clicked(null)
}
