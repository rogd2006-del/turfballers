@echo off
title Turf-Ballers
if not exist "%~dp0.env.local" (
  echo First run: run scripts\setup-local.ps1 before this file. See README.md.
  pause
  exit /b 1
)
echo Starting MySQL, the backend (port 8080) and the website (port 3000)...
start "Turf-Ballers MySQL" powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-mysql.ps1"
timeout /t 8 /nobreak >nul
start "Turf-Ballers backend" powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\start-backend.ps1"
start "Turf-Ballers website" powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0serve.ps1" -Port 3000
timeout /t 25 /nobreak >nul
start http://localhost:3000/login.html
echo Close the three server windows to stop.
