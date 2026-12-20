#!/usr/bin/env bash
# Quita "Mi Inicio" por completo y devuelve el inicio original de Samsung.
set -u
PKG=app.miinicio.launcher
ADB="${ADB:-adb}"
DIR="$(cd "$(dirname "$0")" && pwd)"
command -v "$ADB" >/dev/null 2>&1 || ADB="$DIR/platform-tools/adb"
[ $# -ge 1 ] && "$ADB" connect "$1"
"$ADB" shell am broadcast -a $PKG.UNPROTECT -n $PKG/.AdbCommandReceiver
sleep 2
"$ADB" shell cmd role add-role-holder --user 0 android.app.role.HOME com.sec.android.app.launcher >/dev/null 2>&1
"$ADB" uninstall $PKG && echo "✅ Mi Inicio desinstalado. El teléfono vuelve a su inicio normal."
