@echo off
setlocal
chcp 65001 >nul
pushd "%~dp0" || exit /b 1
powershell.exe -NoLogo -NoProfile -File ".\deploy\windows.ps1" -Action StopProject
if errorlevel 1 (
    echo 关闭失败，请查看上方提示。
    popd
    pause
    exit /b 1
)
popd
echo 已关闭本项目管理的前后端服务。
exit /b 0
