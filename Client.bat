@echo off
cd /d "%~dp0"
call prepare.bat || exit /b 1
java -jar target\colorwars-1.0-game.jar client
if errorlevel 1 pause

