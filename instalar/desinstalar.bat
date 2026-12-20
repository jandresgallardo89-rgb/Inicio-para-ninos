@echo off
REM Quita "Mi Inicio" por completo y devuelve el inicio original de Samsung.
setlocal
set "PKG=app.miinicio.launcher"
set "ADB=adb"
where adb >nul 2>nul
if errorlevel 1 set "ADB=%~dp0platform-tools\adb.exe"
if not "%~1"=="" "%ADB%" connect %~1
"%ADB%" shell am broadcast -a %PKG%.UNPROTECT -n %PKG%/.AdbCommandReceiver
timeout /t 2 /nobreak >nul
"%ADB%" shell cmd role add-role-holder --user 0 android.app.role.HOME com.sec.android.app.launcher >nul 2>nul
"%ADB%" uninstall %PKG%
echo Listo. El telefono vuelve a su inicio normal.
pause
