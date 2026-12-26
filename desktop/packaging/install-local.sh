#!/usr/bin/env bash
# Builds loopdo_ for this laptop and installs it in your home folder (no root):
#   ~/.local/opt/loopdo/loopdo.jar, ~/.local/bin/loopdo, the menu entry, start at login (as ~/settings shows it),
#   and the Plasma desktop widget "loopdo_" (add it from the widget list; it shows the running app's day).
# Needs Java 21+ on the PATH (Arch: jre-openjdk). Usage: desktop/packaging/install-local.sh [--no-autostart] [--no-build]
# Re-running it keeps your choice: start at login is only added on the first install, or with --autostart.
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"; root="$(cd "$here/../.." && pwd)"
first=false; [ -f "$HOME/.local/opt/loopdo/loopdo.jar" ] || first=true
autostart=$first; build=true
for a in "$@"; do case "$a" in --autostart) autostart=true ;; --no-autostart) autostart=false ;; --no-build) build=false ;; esac; done
if $build; then (cd "$root" && JAVA_HOME="${LOOPDO_BUILD_JAVA_HOME:-/opt/android-studio/jbr}" ./gradlew -q :desktop:packageUberJarForCurrentOS); fi
jar=$(ls "$root"/desktop/build/compose/jars/loopdo-linux-x64-*.jar | sort -V | tail -1)
opt="$HOME/.local/opt/loopdo"; bin="$HOME/.local/bin"; apps="$HOME/.local/share/applications"; icons="$HOME/.local/share/icons/hicolor/256x256/apps"
mkdir -p "$opt" "$bin" "$apps" "$icons"
cp "$jar" "$opt/loopdo.jar.new" && mv "$opt/loopdo.jar.new" "$opt/loopdo.jar"
cp "$here/loopdo.png" "$icons/loopdo.png"
# Plasma remembers a picture by its name and goes on showing an old logo (its "icons changed" signal doesn't help: tried).
# So the menu entry's icon is named after what is in it: a new logo is a new name.
icon="loopdo-$(sha256sum "$here/loopdo.png" | cut -c1-8)"
rm -f "$icons"/loopdo-????????.png; cp "$here/loopdo.png" "$icons/$icon.png"
cat > "$bin/loopdo" <<SH
#!/usr/bin/env bash
# Mesa's GLX draws the window smoothly on any GPU and shows the transparent quick-add window; NVIDIA's own GLX hides it,
# and the software fallback is about 6x slower (see renderApiToSet in Main.kt). A value you set yourself is kept.
if [ -z "\${__GLX_VENDOR_LIBRARY_NAME:-}" ] && ldconfig -p 2>/dev/null | grep -q 'libGLX_mesa\.so\.0'; then
  export __GLX_VENDOR_LIBRARY_NAME=mesa
fi
exec java --enable-native-access=ALL-UNNAMED -jar "$opt/loopdo.jar" "\$@"
SH
chmod +x "$bin/loopdo"
sed "s|@BIN@|$bin/loopdo|g; s|^Icon=loopdo$|Icon=$icon|" "$here/loopdo.desktop" > "$apps/loopdo.desktop"
if $autostart; then mkdir -p "$HOME/.config/autostart"; sed "s|@BIN@|$bin/loopdo|g" "$here/loopdo-autostart.desktop" > "$HOME/.config/autostart/loopdo.desktop"; fi
# The widget's own files, and the bus entry with which its "Start it" key starts the app. Nothing else starts it.
data="${XDG_DATA_HOME:-$HOME/.local/share}"; wid="$data/plasma/plasmoids/app.loopdo.widget"
mkdir -p "$(dirname "$wid")" "$data/dbus-1/services"
rm -rf "$wid.new"; cp -r "$root/desktop/plasmoid" "$wid.new"; rm -rf "$wid"; mv "$wid.new" "$wid"
printf '[D-BUS Service]\nName=app.loopdo.Desktop\nExec=%s --background\n' "$bin/loopdo" > "$data/dbus-1/services/app.loopdo.Desktop.service"
# The bus reads a new folder only when told to.
command -v busctl >/dev/null && busctl --user --quiet call org.freedesktop.DBus / org.freedesktop.DBus ReloadConfig >/dev/null 2>&1 || true
command -v update-desktop-database >/dev/null && update-desktop-database -q "$apps" || true
echo "installed: $bin/loopdo (menu: loopdo_)$($autostart && echo ', starts at login')"
