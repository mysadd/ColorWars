@echo off
cd /d "%~dp0"
if exist target\colorwars-1.0-game.jar exit /b 0
call mvnw.cmd -B -ntp -DskipTests package
if errorlevel 1 (
 pause
 exit /b 1
)
exit /b 0

