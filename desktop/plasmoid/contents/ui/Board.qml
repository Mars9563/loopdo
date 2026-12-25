import QtQuick
import QtQuick.Layouts
/** The whole desktop: the day on top, what you track, then habits, tasks, goals and the journal side by side. */
Item {
    id: b
    property var link
    readonly property var s: link.s
    readonly property var day: s.day || ({})
    readonly property var tracks: s.trackers || []
    readonly property var habits: (s.habits || {}).items || []
    readonly property var tasks: s.tasks || ({})
    readonly property var goals: s.goals || ({})
    // It is drawn for 2016 by 1008; a smaller or bigger widget shows the same, smaller or bigger.
    readonly property real k: Math.max(.35, Math.min(width / 2016, height / 1008))
    Layout.minimumWidth: 700; Layout.minimumHeight: 350; Layout.preferredWidth: 2016; Layout.preferredHeight: 1008
    function go(place) { link.act("open", { place: place }) }
    Glass { anchors.fill: parent }
    Item {
        id: page; width: b.width / b.k; height: b.height / b.k; scale: b.k; transformOrigin: Item.TopLeft
        ColumnLayout {
            id: all; anchors { fill: parent; margins: 16 } spacing: 14; visible: b.link.ok; enabled: !card.shown
            Item { Layout.fillWidth: true; Layout.preferredHeight: 212
                Skin { anchors.fill: parent; kind: "bay"; r: 22 }
                Item { anchors { fill: parent; margins: 1 } clip: true
                    Day { id: light; anchors { left: parent.left; leftMargin: 430; right: parent.right; top: parent.top; bottom: parent.bottom } day: b.day }
                    Column { anchors { left: parent.left; leftMargin: 30; verticalCenter: parent.verticalCenter }
                        Say { text: b.day.title || ""; font { pixelSize: 46; weight: Font.ExtraBold; letterSpacing: -2 } color: "#e3e8f5" }
                        Say { text: light.read || b.day.left || ""; width: 390; font.pixelSize: 16; color: "#d5dcec" }
                        Row { topPadding: 15; spacing: 30
                            Repeater { model: (b.day.counters || []).length
                                Column { required property int index; readonly property var c: (b.day.counters || [])[index] || ({}); Say { text: c.n ?? ""; font { pixelSize: 19; weight: Font.Bold } color: "#ffffff" } Say { text: c.name || ""; font.pixelSize: 13; color: "#c3c8d6" } } } } }
                    Tap { width: 420; height: parent.height; name: "Open today"; onClicked: b.go("today") } } }
            RowLayout { Layout.fillWidth: true; Layout.preferredHeight: 166; Layout.maximumHeight: 166; spacing: 14; visible: b.tracks.length > 0
                Repeater { model: b.tracks.length
                    Loader { required property int index; readonly property var t: b.tracks[index] || ({}); Layout.fillWidth: true; Layout.fillHeight: true; Layout.preferredWidth: t.key === "water" || t.key === "sleep" ? 115 : 100
                        sourceComponent: t.key === "water" ? water : tile
                        Component { id: water; Water { t: parent ? parent.t : ({}); onPour: b.link.act("pour"); onOpen: b.go("water") } }
                        Component { id: tile; Tile { t: parent && parent.t.hue ? parent.t : ({ hue: ["#8d6bff", "#e05cf0"] }); onOpen: b.go(t.key); onAdd: t.key === "food" ? card.open("eat", t) : t.key === "money" ? card.open("spend", t) : t.book ? card.open("read", t) : b.go(t.key) } } } } }
            RowLayout { Layout.fillWidth: true; Layout.fillHeight: true; spacing: 14
                Bay { title: "Habits"; note: (b.s.habits || {}).note || ""; Layout.preferredWidth: 128; onOpen: b.go("habits")
                    Say { visible: !b.habits.length; text: "No habits due today."; color: "#c3c8d6"; font.pixelSize: 14 }
                    Item { id: pads; Layout.fillWidth: true; Layout.fillHeight: true; Layout.topMargin: 3; Layout.bottomMargin: 18; clip: false
                        readonly property int rows: Math.max(1, Math.ceil(b.habits.length / 2)); readonly property real tall: Math.max(96, Math.min(176, (height - 12 * (rows - 1)) / rows)); readonly property bool fits: rows * tall + 12 * (rows - 1) <= height + 1
                        Flickable { anchors.fill: parent; anchors.margins: -6; clip: !pads.fits; interactive: !pads.fits; contentHeight: grid.height + 12; boundsBehavior: Flickable.StopAtBounds
                            Grid { id: grid; x: 6; y: 6; width: pads.width; columns: 2; spacing: 12
                                Repeater { model: b.habits.length
                                    HabitPad { required property int index; width: (pads.width - 12) / 2; height: pads.tall; h: b.habits[index] || ({}); onPress: b.link.act("habit", { id: h.id }); onOpen: b.go("habit:" + h.id) } } } } } }
                Bay { title: "Tasks"; note: b.tasks.note || ""; Layout.preferredWidth: 100; onOpen: b.go("tasks")
                    keys: Metal { icon: "plus"; text: "Add"; name: "Add a task"; onPress: card.open("add") }
                    Scroll { Layout.fillWidth: true; Layout.fillHeight: true
                        Repeater { model: (b.tasks.late || []).length; Line { required property int index; first: index === 0; t: (b.tasks.late || [])[index] || ({}); onTick: b.link.act("task", { id: t.id }); onOpen: b.go("task:" + t.id) } }
                        Repeater { model: (b.tasks.today || []).length; Line { required property int index; first: index === 0 && !(b.tasks.late || []).length; t: (b.tasks.today || [])[index] || ({}); onTick: b.link.act("task", { id: t.id }); onOpen: b.go("task:" + t.id) } }
                        Say { visible: !(b.tasks.late || []).length && !(b.tasks.today || []).length; text: "Nothing due today."; color: "#c3c8d6"; font.pixelSize: 14; height: 40 }
                        Say { visible: (b.tasks.soon || []).length > 0; text: "Coming up"; font.weight: Font.Bold; height: 62; topPadding: 14 }
                        Repeater { model: (b.tasks.soon || []).length; Line { required property int index; first: index === 0; t: (b.tasks.soon || [])[index] || ({}); onTick: b.link.act("task", { id: t.id }); onOpen: b.go("task:" + t.id) } }
                        Metal { visible: (b.tasks.more || 0) > 0; flat: true; text: b.tasks.more + " more in your lists"; px: 13; onPress: b.go("tasks"); x: -16 } } }
                Bay { title: "Goals"; note: b.goals.note || ""; Layout.preferredWidth: 100; onOpen: b.go("goals")
                    Scroll { Layout.fillWidth: true; Layout.fillHeight: true; spacing: 13
                        Item { width: 1; height: 1 }
                        Say { visible: !(b.goals.chains || []).length; width: parent.width; wrapMode: Text.Wrap; text: "Nothing here yet. Make a goal in the app, then let your habits and tasks feed it."; color: "#c3c8d6"; font.pixelSize: 14 }
                        Repeater { model: (b.goals.chains || []).length; GoalCard { required property int index; c: (b.goals.chains || [])[index] || ({}); onOpen: b.go("goal:" + c.id) } }
                        Item { visible: (b.goals.years || []).length > 0; width: parent.width; height: 36; Say { text: "This year"; font.weight: Font.Bold; anchors.bottom: parent.bottom } Say { text: b.goals.year || ""; anchors { right: parent.right; bottom: parent.bottom } font.pixelSize: 14; color: "#c3c8d6" } }
                        Grid { width: parent.width; columns: 2; spacing: 11; Repeater { model: (b.goals.years || []).length; YearTile { required property int index; width: (parent.width - 11) / 2; g: (b.goals.years || [])[index] || ({ hue: ["#fff", "#fff"] }); onOpen: b.go(g.id) } } } } }
                Journal { s: b.s.journal || ({}); link: b.link; clock: b.day.clock || ""; Layout.preferredWidth: 100 }
            }
        }
        // Without a day: why, and the one key that helps.
        Column { visible: !b.link.ok; anchors.centerIn: parent; spacing: 16; width: 620
            Say { width: parent.width; horizontalAlignment: Text.AlignHCenter; font { pixelSize: 30; weight: Font.ExtraBold } text: "loopdo_" }
            Say { width: parent.width; horizontalAlignment: Text.AlignHCenter; wrapMode: Text.Wrap; elide: Text.ElideNone; font.pixelSize: 16; color: "#d5dcec"
                text: ({ closed: "loopdo_ isn't running.", failed: "loopdo_ didn't start. Open it from the menu once.", wait: "One moment", out: "You are signed out.", blocked: "Another account still has changes to upload. Open loopdo_ to see them.", setup: "Finish setting up loopdo_ on your phone first." })[b.s.state] || "" }
            Metal { visible: b.s.state !== "wait"; anchors.horizontalCenter: parent.horizontalCenter; pale: true; text: b.s.state === "closed" || b.s.state === "failed" ? "Start it" : "Open loopdo_"; onPress: b.link.alive ? b.go("") : b.link.start() } }
        Card { id: card; anchors.fill: parent; link: b.link }
        // What the last press did, and the way back.
        Item { id: said; readonly property var m: b.s.said || null; property string text: ""; property string about: ""; property bool undo: false; property bool bad: false
            onMChanged: if (m) { if (m.id !== about) { text = m.text; about = m.id; undo = m.undo; bad = m.bad; hide.restart(); up = true } } else up = false
            property bool up: false
            Timer { id: hide; interval: said.undo ? 6000 : 4500; onTriggered: if (over.hovered) restart(); else { said.up = false; b.link.act("hush", { id: said.about }) } }
            anchors { horizontalCenter: parent.horizontalCenter; bottom: parent.bottom; bottomMargin: up ? 34 : 14 } width: words.width + 50; height: 54; opacity: up ? 1 : 0; visible: opacity > 0
            Behavior on opacity { NumberAnimation { duration: 160 } } Behavior on anchors.bottomMargin { NumberAnimation { duration: 200; easing.type: Easing.OutCubic } }
            HoverHandler { id: over }
            Skin { anchors.fill: parent; anchors.margins: -26; kind: "card"; r: 18 }
            Row { id: words; anchors.centerIn: parent; spacing: 16
                Say { text: said.text.charAt(0).toUpperCase() + said.text.slice(1); color: said.bad ? "#ffaca1" : "#f4f6fd"; anchors.verticalCenter: parent.verticalCenter }
                Metal { visible: said.undo; flat: true; text: "Undo"; ink: "#a9c8ff"; implicitWidth: 60; anchors.verticalCenter: parent.verticalCenter; onPress: { said.up = false; b.link.act("undo", { id: said.about }) } } } }
    }
}
