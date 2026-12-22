@echo off
setlocal
chcp 65001 >nul
pushd "%~dp0" || exit /b 1
powershell.exe -NoLogo -NoProfile -File ".\deploy\windows.ps1" -Action StartProject
if errorlevel 1 (
    echo 启动失败，请查看上方提示和 logs 目录中的日志。
    popd
    pause
    exit /b 1
)
popd
echo 已启动 http://127.0.0.1:8180/
if /i not "%~1"=="--no-browser" start "" "http://127.0.0.1:8180/"
exit /b 0
