@echo off
chcp 65001 >nul
setlocal enabledelayedexpansion

set "SCRCPY_DIR="
for /f "delims=" %%I in ('where scrcpy.exe 2^>nul') do (
    if not defined SCRCPY_DIR set "SCRCPY_DIR=%%~dpI"
)

if not defined SCRCPY_DIR (
    for /d %%P in ("%LOCALAPPDATA%\Microsoft\WinGet\Packages\Genymobile.scrcpy*") do (
        for /d %%V in ("%%~fP\scrcpy-*") do (
            if exist "%%~fV\scrcpy.exe" set "SCRCPY_DIR=%%~fV\"
        )
    )
)

if not defined SCRCPY_DIR (
    echo [错误] 未找到 scrcpy，请先运行: winget install Genymobile.scrcpy
    pause
    exit /b 1
)

set "DEVICE_FOUND="
for /f "skip=1 tokens=1,2" %%A in ('"%SCRCPY_DIR%adb.exe" devices 2^>nul') do (
    if "%%B"=="device" set "DEVICE_FOUND=%%A"
)

if not defined DEVICE_FOUND (
    echo [提示] 未检测到已连接的 Android 手机。
    echo 请确认数据线已连接、手机已开启「USB 调试」并点击信任此电脑。
    echo.
    pause
    exit /b 1
)

pushd "%SCRCPY_DIR%"
if exist "scrcpy-noconsole.vbs" (
    start "" wscript //nologo "%SCRCPY_DIR%scrcpy-noconsole.vbs" --max-fps 60 --stay-awake --no-audio --window-height 880 --window-title "PhoneBrowser"
) else (
    start "" "%SCRCPY_DIR%scrcpy.exe" --max-fps 60 --stay-awake --no-audio --window-height 880 --window-title "PhoneBrowser"
)
popd
exit /b 0
