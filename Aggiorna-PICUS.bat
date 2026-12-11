@echo off
setlocal
title PICUS - Aggiornamento
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0PICUS-Launcher.ps1" -Mode Update
set "picus_exit=%ERRORLEVEL%"
if /i not "%~1"=="nopause" pause
exit /b %picus_exit%
