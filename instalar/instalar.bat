@echo off
REM Instala y configura "Mi Inicio" en el telefono conectado por adb (cable USB o Wi-Fi).
REM Uso:  doble clic en instalar.bat
REM       o en una consola:  instalar.bat 192.168.1.50:5555   (conecta primero por Wi-Fi)
setlocal
chcp 65001 >nul
set "PKG=app.miinicio.launcher"
set "DIR=%~dp0"
set "APK=%DIR%MiInicio.apk"
set "ADB=adb"
where adb >nul 2>nul
if errorlevel 1 (
  if exist "%DIR%platform-tools\adb.exe" (
    set "ADB=%DIR%platform-tools\adb.exe"
  ) else (
    goto :noadb
  )
)
if not exist "%APK%" goto :noapk

if not "%~1"=="" (
  echo Conectando por Wi-Fi a %~1
  "%ADB%" connect %~1
)

"%ADB%" get-state >nul 2>nul
if errorlevel 1 goto :nodevice
echo.
echo Telefono conectado:
"%ADB%" shell getprop ro.product.model

echo.
echo [1/6] Instalando Mi Inicio...
"%ADB%" install -r -g "%APK%"
if errorlevel 1 goto :fail

echo.
echo [2/6] Poniendolo como pantalla de inicio principal...
"%ADB%" shell cmd role add-role-holder --user 0 android.app.role.HOME %PKG% >nul 2>nul
"%ADB%" shell cmd package set-home-activity --user 0 %PKG%/.HomeActivity >nul 2>nul
"%ADB%" shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | findstr /C:"%PKG%" >nul
if errorlevel 1 (echo    AVISO: hazlo en el telefono: Ajustes - Aplicaciones - Aplicaciones predeterminadas - Pantalla de inicio - Mi Inicio) else (echo    OK: Mi Inicio es el inicio principal)

echo.
echo [3/6] Permiso de autorreparacion del bloqueo...
"%ADB%" shell pm grant %PKG% android.permission.WRITE_SECURE_SETTINGS
echo    OK

echo.
echo [4/6] Activando el bloqueo de apps no permitidas...
"%ADB%" shell am broadcast -a %PKG%.SETUP -n %PKG%/.AdbCommandReceiver >nul 2>nul
"%ADB%" shell settings get secure enabled_accessibility_services | findstr /C:"%PKG%" >nul
if errorlevel 1 (echo    AVISO: activalo a mano: Ajustes - Accesibilidad - Apps instaladas - Mi Inicio Proteccion) else (echo    OK: bloqueo activo)

echo.
echo [5/6] Proteccion contra desinstalacion...
"%ADB%" shell dpm set-active-admin %PKG%/.AdminReceiver
"%ADB%" shell dumpsys device_policy | findstr /C:"%PKG%" >nul
if errorlevel 1 (echo    AVISO: activalo desde el Panel del adulto - Estado de la proteccion) else (echo    OK: el nino no puede desinstalarlo)

echo.
echo [6/6] Bateria sin restricciones...
"%ADB%" shell dumpsys deviceidle whitelist +%PKG% >nul 2>nul
"%ADB%" shell cmd appops set %PKG% RUN_ANY_IN_BACKGROUND allow >nul 2>nul
"%ADB%" shell cmd appops set %PKG% RUN_IN_BACKGROUND allow >nul 2>nul
echo    OK

"%ADB%" shell input keyevent KEYCODE_HOME >nul 2>nul
"%ADB%" shell am start -n %PKG%/.HomeActivity >nul 2>nul
echo.
echo ===============================================================
echo  Instalacion terminada.
echo  Sigue en el telefono: crea tu clave de adulto, escribe el
echo  nombre del nino y elige sus apps.
echo  Para volver a los ajustes: manten presionado el candado
echo  de arriba a la derecha y escribe la clave.
echo ===============================================================
pause
exit /b 0

:noadb
echo No encuentro adb. Descarga Android Platform Tools desde
echo   https://developer.android.com/tools/releases/platform-tools
echo y descomprime la carpeta platform-tools junto a este archivo.
pause
exit /b 1

:noapk
echo No encuentro MiInicio.apk junto a este archivo.
pause
exit /b 1

:nodevice
echo No hay ningun telefono listo, o hay mas de uno conectado. Revisa:
echo  - Depuracion USB o inalambrica activada en Opciones de desarrollador
echo  - Que aceptaste el aviso "Permitir depuracion" en el telefono
echo  - Si hay varios dispositivos, desconecta los demas
"%ADB%" devices
pause
exit /b 1

:fail
echo Fallo la instalacion. Revisa el mensaje de arriba.
pause
exit /b 1
