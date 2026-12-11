@echo off
setlocal
title PICUS - Server locale
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0PICUS-Launcher.ps1" -Mode Start
set "picus_exit=%ERRORLEVEL%"
if not "%picus_exit%"=="0" pause
exit /b %picus_exit%
