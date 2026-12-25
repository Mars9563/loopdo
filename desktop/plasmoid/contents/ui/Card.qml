import QtQuick
import QtQuick.Layouts
/** A card over the widget to write one thing down: a task, a meal, pages, a spend. */
Item {
    id: k
    property var link
    property string what: ""
    property var t: ({})
    property string mark: ""
    property string pick: ""
    property string list: ""
    property int part: 0
    property bool at: false
    readonly property var tasks: link.s.tasks || ({})
    readonly property bool shown: what !== ""
    readonly property int num: parseInt(number.text) || 0
    readonly property int more: at ? num - (t.at || 0) : num
    readonly property bool ready: !mark && (what === "add" ? one.text.trim() !== "" : what === "eat" ? num > 0 && num <= 20000 : what === "read" ? more > 0 : /^\d{1,10}(\.\d{0,2})?$/.test(number.text.replace(/,/g, "")) && parseFloat(number.text.replace(/,/g, "")) > 0 && pick !== "")
    enabled: shown; visible: opacity > 0; opacity: shown ? 1 : 0; Behavior on opacity { NumberAnimation { duration: 150 } }
    function open(kind, about) {
        t = about || ({}); one.text = ""; number.text = ""; mark = ""; at = false; list = "";
        part = t.part || 0; pick = kind === "add" ? ((tasks.days || [])[0] || {}).date || "" : kind === "spend" ? (((t.categories || [])[0]) || {}).id || "" : "";
        what = kind; (kind === "add" ? one : number).input.forceActiveFocus();
    }
    function shut() { what = ""; k.forceActiveFocus() }
    function go() {
        if (!ready) return;
        if (what === "add") mark = link.send("add", { title: one.text.trim(), due: pick, list: list });
        else if (what === "eat") mark = link.send("eat", { kcal: String(num), part: String(part), what: one.text.trim() });
        else if (what === "read") mark = link.send("read", { book: t.book, pages: String(more) });
        else mark = link.send("spend", { amount: number.text, category: pick, what: one.text.trim() });
    }
    function plus(n) { const base = at && !number.text ? t.at || 0 : num, top = what === "read" ? (at ? t.pages : t.pages - t.at) : 20000; number.text = String(Math.min(top, base + n)) }
    Connections { target: k.link; function onSChanged() { if (k.mark && k.link.s.saved === k.mark) k.shut(); else if (k.mark && k.link.s.said && k.link.s.said.bad) k.mark = "" } }
    Keys.onEscapePressed: shut()
    Rectangle { anchors.fill: parent; radius: 44; color: Qt.rgba(.024, .03, .063, .5); MouseArea { anchors.fill: parent; hoverEnabled: true; acceptedButtons: Qt.AllButtons; onClicked: k.shut(); onWheel: (w) => w.accepted = true } }
    Item {
        id: box; width: 480; height: col.implicitHeight + 46; anchors.centerIn: parent; scale: .96 + .04 * k.opacity
        MouseArea { anchors.fill: parent; acceptedButtons: Qt.AllButtons; hoverEnabled: true }
        Skin { anchors.fill: parent; anchors.margins: -26; kind: "card"; r: 24 }
        component Pick: Metal { height: 38; px: 13; light: "#c3d2f2" }
        component Head: Say { font { pixelSize: 14; weight: Font.DemiBold } color: "#c3c8d6"; Layout.topMargin: 6 }
        ColumnLayout {
            id: col; anchors { left: parent.left; right: parent.right; top: parent.top; margins: 23 } spacing: 11
            Say { text: ({ add: "New task", eat: "Food", read: k.t.title || "Pages", spend: "Add a spend" })[k.what] || ""; Layout.fillWidth: true; font { pixelSize: 20; weight: Font.Bold } }
            Field { id: one; Layout.fillWidth: true; Layout.row: 1; visible: k.what === "add" || k.what === "spend"; hint: k.what === "add" ? "What needs doing?" : "Vegetables, bus, shampoo..."; onEnter: k.what === "add" ? k.go() : number.input.forceActiveFocus() }
            Head { visible: k.what === "add"; text: "When" }
            Flow { visible: k.what === "add"; Layout.fillWidth: true; spacing: 9
                Repeater { model: (k.tasks.days || []).concat([{ name: "No date", date: "" }]); Pick { required property var modelData; text: modelData.name; on: k.pick === modelData.date; onPress: k.pick = modelData.date } } }
            Head { visible: k.what === "add" && (k.tasks.lists || []).length > 0; text: "List" }
            Flow { visible: k.what === "add" && (k.tasks.lists || []).length > 0; Layout.fillWidth: true; spacing: 9
                Repeater { model: [{ id: "", name: "Inbox" }].concat(k.tasks.lists || []); Pick { required property var modelData; text: modelData.name; on: k.list === modelData.id; onPress: k.list = modelData.id } } }
            Flow { visible: k.what === "eat"; Layout.fillWidth: true; spacing: 9
                Repeater { model: k.what === "eat" ? k.t.parts || [] : []; Pick { required property var modelData; required property int index; text: modelData.name; light: modelData.hue[0]; on: k.part === index; onPress: k.part = index } } }
            Row { visible: k.what === "read"; spacing: 9; Pick { text: "Pages I read"; on: !k.at; onPress: { k.at = false; number.text = "" } } Pick { text: "Page I'm on"; on: k.at; onPress: { k.at = true; number.text = "" } } }
            Head { visible: k.what === "spend"; text: "Category" }
            Flow { visible: k.what === "spend"; Layout.fillWidth: true; spacing: 9
                Repeater { model: k.what === "spend" ? k.t.categories || [] : []; Pick { required property var modelData; text: modelData.name; light: modelData.hue[0]; on: k.pick === modelData.id; onPress: k.pick = modelData.id } }
                Say { visible: k.what === "spend" && !(k.t.categories || []).length; text: "Make your first category in the app."; color: "#c3c8d6"; font.pixelSize: 14 } }
            Field { id: number; Layout.fillWidth: true; visible: k.what !== "add"; big: true; hint: "0"; before: k.what === "spend" ? k.t.sign || "" : ""; after: k.what === "eat" ? "kcal" : k.what === "read" ? (k.at ? "of " + k.t.pages : "pages") : ""; onEnter: k.go()
                validator: RegularExpressionValidator { regularExpression: k.what === "spend" && k.t.cents ? /[\d,]{0,11}(\.\d{0,2})?/ : /\d{0,6}/ } }
            Row { visible: k.what === "eat" || k.what === "read"; spacing: 9
                Repeater { model: k.what === "eat" ? [50, 100, 250, 500] : k.at ? [1, 10] : [1, 5, 10, 20]; Pick { required property int modelData; width: 88; text: "+" + modelData; onPress: k.plus(modelData) } } }
            Field { id: note; Layout.fillWidth: true; visible: k.what === "eat"; hint: "What was it? (optional)"; text: one.text; onTextChanged: if (visible) one.text = text; onEnter: k.go() }
            Say { visible: k.what === "read"; Layout.fillWidth: true; font.pixelSize: 14; color: "#c3c8d6"; text: "You are on page " + (k.t.at || 0) + (k.more > 0 ? ", this takes you to " + Math.min(k.t.pages, k.t.at + k.more) + "." : ".") }
            RowLayout { Layout.fillWidth: true; Layout.topMargin: 8; spacing: 10
                Metal { flat: true; text: "More in loopdo_"; px: 13; onPress: { const p = { add: "tasks", eat: "food", read: "reading", spend: "money" }[k.what]; k.shut(); k.link.act("open", { place: p }) } }
                Item { Layout.fillWidth: true }
                Metal { flat: true; text: "Cancel"; onPress: k.shut() }
                Metal { pale: true; text: k.what === "eat" || k.what === "read" ? "Log it" : "Add"; implicitWidth: 92; enabled: k.ready; onPress: k.go() } }
        }
    }
}
