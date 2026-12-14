@echo off
setlocal
if not exist out mkdir out
dir /s /B src\*.java > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
if %errorlevel% neq 0 (
    del sources.txt
    exit /b %errorlevel%
)
del sources.txt
java -cp out com.ridehailing.check.SelfCheck
if %errorlevel% neq 0 exit /b %errorlevel%
java -cp out com.ridehailing.app.ChennaiRideApp
