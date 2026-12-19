@echo off
setlocal enabledelayedexpansion
cd /d "%~dp0"

if not exist "out\production\RoundRobinRacingGame" (
    mkdir "out\production\RoundRobinRacingGame"
)

echo [Build] Collecting Java source files...
if exist "sources.list" del "sources.list"
for /r "src" %%f in (*.java) do echo "%%f">> sources.list

echo [Build] Compiling with javac (UTF-8)...
javac -encoding UTF-8 -d "out\production\RoundRobinRacingGame" @sources.list
set BUILD_ERR=%ERRORLEVEL%
del "sources.list"

if not %BUILD_ERR%==0 (
    echo [Build] FAILED with error code %BUILD_ERR%.
    exit /b %BUILD_ERR%
)

echo [Run] Starting Round-Robin Racing Game...
java -cp "out\production\RoundRobinRacingGame" com.aiu.os.rrrace.Main %*
endlocal
