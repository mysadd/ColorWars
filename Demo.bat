@echo off
cd /d "%~dp0"
call prepare.bat || exit /b 1
powershell -NoProfile -Command "try { $null=Invoke-RestMethod http://localhost:8090/leaderboard -TimeoutSec 2; exit 0 } catch {exit 1}"
if errorlevel 1 start "Color Wars Server" cmd /c Server.bat
echo Waiting for the server...
powershell -NoProfile -Command "for($i=0;$i -lt 45;$i++){try{$null=Invoke-RestMethod http://localhost:8090/leaderboard -TimeoutSec 1;exit 0}catch{Start-Sleep -Seconds 1}};exit 1"
if errorlevel 1 (
 echo Server unavailable. Check logs\colorwars.log
 pause
 exit /b 1
)
start "Player 1" cmd /c Client.bat
start "Player 2" cmd /c Client.bat
