@echo off
REM ============================================================================================
REM  File:        start_mongodb.bat
REM  Project:     Grazioso Salvare Dashboard (CS 340 artifact, enhanced)
REM  Course:      CS 499 Computer Science Capstone, Southern New Hampshire University
REM  Author:      Matthew Randall
REM  Created:     November 25, 2026
REM  Version:     1.0
REM
REM  Description: Starts this project's own MongoDB server, with logins required (--auth), on
REM               port 27018 and reachable only from this computer (--bind_ip 127.0.0.1).
REM               --noscripting turns off server-side JavaScript ($where, $function and
REM               $accumulator), which the dashboard never uses, as MongoDB's security
REM               checklist recommends.
REM
REM  A separate server is used so that turning on logins does not affect the MongoDB service on
REM  the default port 27017, which the CS 465 Travlr project connects to without a password.
REM
REM  The data files are kept in %LOCALAPPDATA%\GraziosoSalvare rather than in the project
REM  folder, because the project lives in OneDrive, and OneDrive syncing database files while
REM  the server has them open can corrupt them.
REM
REM  Leave this window open while using the dashboard. Press Ctrl+C in it to stop the server.
REM ============================================================================================
setlocal

set "MONGOD="
REM Use the newest MongoDB Server installed in the standard location.
for /d %%D in ("%ProgramFiles%\MongoDB\Server\*") do (
    if exist "%%D\bin\mongod.exe" set "MONGOD=%%D\bin\mongod.exe"
)
REM Otherwise, use mongod if it is on the PATH.
if not defined MONGOD (
    for /f "delims=" %%P in ('where mongod 2^>nul') do set "MONGOD=%%P"
)
if not defined MONGOD (
    echo Could not find mongod.exe. Install MongoDB Community Server from
    echo https://www.mongodb.com/try/download/community and run this file again.
    pause
    exit /b 1
)

set "DATA_DIR=%LOCALAPPDATA%\GraziosoSalvare\mongo-data"
set "LOG_DIR=%LOCALAPPDATA%\GraziosoSalvare\mongo-log"
if not exist "%DATA_DIR%" mkdir "%DATA_DIR%"
if not exist "%LOG_DIR%" mkdir "%LOG_DIR%"

echo.
echo Starting the Grazioso Salvare MongoDB server
echo   Program: %MONGOD%
echo   Port:    27018 (this computer only, login required, server-side JavaScript off)
echo   Data:    %DATA_DIR%
echo   Log:     %LOG_DIR%\mongod.log
echo.
echo Leave this window open while you use the dashboard. Press Ctrl+C to stop the server.
echo.

"%MONGOD%" --dbpath "%DATA_DIR%" --port 27018 --bind_ip 127.0.0.1 --auth --noscripting ^
    --logpath "%LOG_DIR%\mongod.log" --logappend

echo.
echo The MongoDB server has stopped. If that was not expected, the reason is at the end of
echo %LOG_DIR%\mongod.log
pause
