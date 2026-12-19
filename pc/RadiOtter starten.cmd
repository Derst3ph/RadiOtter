@echo off
if not exist "%~dp0RadiOtter.ps1" (
  echo Bitte zuerst die ZIP-Datei entpacken und dann erneut doppelklicken.
  pause
  exit /b 1
)
start "" powershell -NoProfile -ExecutionPolicy Bypass -WindowStyle Hidden -File "%~dp0RadiOtter.ps1"
