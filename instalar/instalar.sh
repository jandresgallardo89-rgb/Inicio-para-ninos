#!/usr/bin/env bash
# Instala y configura "Mi Inicio" en el teléfono conectado por adb (cable USB o Wi-Fi).
#
# Uso:   ./instalar.sh                 (teléfono ya conectado: "adb devices" lo muestra)
#        ./instalar.sh 192.168.1.50:5555   (conecta primero por Wi-Fi a esa IP:puerto)
set -u

PKG="app.miinicio.launcher"
HOME_ACT="$PKG/.HomeActivity"
ADMIN="$PKG/.AdminReceiver"
CMDS="$PKG/.AdbCommandReceiver"
DIR="$(cd "$(dirname "$0")" && pwd)"
APK="$DIR/MiInicio.apk"

ADB="${ADB:-adb}"
if ! command -v "$ADB" >/dev/null 2>&1; then
  [ -x "$DIR/platform-tools/adb" ] && ADB="$DIR/platform-tools/adb"
fi
if ! command -v "$ADB" >/dev/null 2>&1 && [ ! -x "$ADB" ]; then
  echo "❌ No encuentro 'adb'. Descarga Android Platform Tools:"
  echo "   https://developer.android.com/tools/releases/platform-tools"
  echo "   y descomprime la carpeta 'platform-tools' junto a este script."
  exit 1
fi
[ -f "$APK" ] || { echo "❌ No encuentro $APK"; exit 1; }

ok()   { printf "   ✅ %s\n" "$1"; }
warn() { printf "   ⚠️  %s\n" "$1"; }
step() { printf "\n▶ %s\n" "$1"; }
sh_()  { "$ADB" shell "$@" 2>&1 | tr -d '\r'; }

if [ $# -ge 1 ]; then
  step "Conectando por Wi-Fi a $1"
  "$ADB" connect "$1"
fi

step "Buscando el teléfono"
DEVICES=$("$ADB" devices | awk 'NR>1 && $2=="device"{print $1}')
COUNT=$(printf "%s\n" "$DEVICES" | grep -c .)
if [ "$COUNT" -eq 0 ]; then
  echo "❌ No hay ningún teléfono listo. Revisa:"
  echo "   • Depuración USB (o inalámbrica) activada en Opciones de desarrollador"
  echo "   • Que aceptaste el aviso \"¿Permitir depuración?\" en la pantalla del teléfono"
  "$ADB" devices
  exit 1
fi
if [ "$COUNT" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
  echo "❌ Hay varios dispositivos conectados:"; printf "   %s\n" $DEVICES
  echo "   Elige uno así:  ANDROID_SERIAL=<id> ./instalar.sh"
  exit 1
fi
MODEL=$(sh_ getprop ro.product.model); SDK=$(sh_ getprop ro.build.version.sdk)
ok "Conectado: $MODEL (Android API $SDK)"

step "1/6 Instalando Mi Inicio"
if "$ADB" install -r -g "$APK"; then ok "App instalada"; else echo "❌ Falló la instalación"; exit 1; fi

step "2/6 Poniéndolo como pantalla de inicio principal"
sh_ cmd role add-role-holder --user 0 android.app.role.HOME "$PKG" >/dev/null
sh_ cmd package set-home-activity --user 0 "$HOME_ACT" >/dev/null
if sh_ cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | grep -q "$PKG"; then
  ok "Mi Inicio es el inicio principal"
else
  warn "No se pudo fijar solo. En el teléfono: Ajustes > Aplicaciones > Aplicaciones predeterminadas > Pantalla de inicio > Mi Inicio"
fi

step "3/6 Permiso de autorreparación del bloqueo"
if sh_ pm grant "$PKG" android.permission.WRITE_SECURE_SETTINGS | grep -qi "exception\|error"; then
  warn "No se pudo otorgar (algunos equipos lo bloquean)"
else
  ok "Permiso otorgado"
fi

step "4/6 Activando el bloqueo de apps no permitidas"
RES=$(sh_ am broadcast -a "$PKG.SETUP" -n "$CMDS")
if sh_ settings get secure enabled_accessibility_services | grep -q "$PKG"; then
  ok "Bloqueo activo"
else
  warn "Actívalo a mano: Ajustes > Accesibilidad > Apps instaladas > Mi Inicio · Protección"
  echo "      ($RES)"
fi

step "5/6 Protección contra desinstalación"
OUT=$(sh_ dpm set-active-admin "$ADMIN")
if sh_ dumpsys device_policy | grep -q "$PKG"; then
  ok "Protegido: el niño no puede desinstalarlo"
else
  warn "No se activó ($OUT). Actívalo desde el Panel del adulto > Estado de la protección"
fi

step "6/6 Batería sin restricciones (para que Android no lo pause)"
sh_ dumpsys deviceidle whitelist +"$PKG" >/dev/null
sh_ cmd appops set "$PKG" RUN_ANY_IN_BACKGROUND allow >/dev/null
sh_ cmd appops set "$PKG" RUN_IN_BACKGROUND allow >/dev/null
if sh_ dumpsys deviceidle whitelist | grep -q "$PKG"; then ok "Sin restricciones de batería"; else warn "Revisa: Ajustes > Batería > Límites de uso en segundo plano"; fi

step "Abriendo Mi Inicio en el teléfono"
sh_ input keyevent KEYCODE_HOME >/dev/null
sh_ am start -n "$HOME_ACT" >/dev/null
ok "Listo"

cat <<'EOF'

🎉 Instalación terminada.
   Sigue en el teléfono: crea tu clave de adulto, escribe el nombre del niño y elige sus apps.
   Para volver a los ajustes: mantén presionado el candado 🔒 (arriba a la derecha) y escribe la clave.
EOF
