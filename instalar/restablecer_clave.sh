#!/usr/bin/env bash
# Borra la clave olvidada de "Mi Inicio" (las apps elegidas se conservan).
# Solo funciona desde un computador autorizado con depuración USB.
set -u
ADB="${ADB:-adb}"
DIR="$(cd "$(dirname "$0")" && pwd)"
command -v "$ADB" >/dev/null 2>&1 || ADB="$DIR/platform-tools/adb"
[ $# -ge 1 ] && "$ADB" connect "$1"
"$ADB" shell am broadcast -a app.miinicio.launcher.RESET_PIN -n app.miinicio.launcher/.AdbCommandReceiver
"$ADB" shell am start -n app.miinicio.launcher/.HomeActivity >/dev/null 2>&1
echo "✅ Clave borrada. En el teléfono aparecerá el asistente para crear una nueva."
