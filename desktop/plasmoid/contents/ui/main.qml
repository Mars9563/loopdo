import QtQuick
import org.kde.plasma.plasmoid
import org.kde.plasma.core as PlasmaCore

PlasmoidItem {
    id: root
    Plasmoid.backgroundHints: PlasmaCore.Types.NoBackground
    preferredRepresentation: fullRepresentation
    switchWidth: 0; switchHeight: 0
    toolTipMainText: "loopdo_"; toolTipSubText: ""
    Link { id: app }
    fullRepresentation: Board { link: app }
}
