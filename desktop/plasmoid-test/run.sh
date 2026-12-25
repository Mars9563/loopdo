#!/usr/bin/env bash
# Tests of the desktop widget's own part. Needs the sample day that WidgetStateTest writes (./gradlew :desktop:test).
cd "$(dirname "$0")" && QT_QPA_PLATFORM="${QT_QPA_PLATFORM:-offscreen}" QML_XHR_ALLOW_FILE_READ=1 exec timeout 100 /usr/lib/qt6/bin/qmltestrunner -input tst_board.qml "$@"
