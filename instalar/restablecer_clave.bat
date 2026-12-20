@echo off
REM Borra la clave olvidada de "Mi Inicio" (las apps elegidas se conservan).
setlocal
set "ADB=adb"
where adb >nul 2>nul
if errorlevel 1 set "ADB=%~dp0platform-tools\adb.exe"
if not "%~1"=="" "%ADB%" connect %~1
"%ADB%" shell am broadcast -a app.miinicio.launcher.RESET_PIN -n app.miinicio.launcher/.AdbCommandReceiver
"%ADB%" shell am start -n app.miinicio.launcher/.HomeActivity >nul 2>nul
echo Clave borrada. En el telefono aparecera el asistente para crear una nueva.
pause
