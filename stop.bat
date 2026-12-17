@echo off
title MiniChain 停止服务
setlocal

echo ============================================================
echo   MiniChain 停止所有服务
echo ============================================================
echo.

rem ---------- 停止后端 6 个微服务 ----------
rem 按命令行精确匹配 minichain-*.jar 的 java 进程（进程名均为 java.exe）
rem 不再依赖 WINDOWTITLE（start /min 窗口标题可能不准确）与已弃用的 wmic。
echo [停止] 后端服务...
powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" | Where-Object { $_.CommandLine -like '*minichain-*.jar*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"

rem ---------- 停止前端 3 端 ----------
rem 匹配 node.exe 中带 vite 的进程（start.bat 用 node node_modules\vite\bin\vite.js 启动）
echo [停止] 前端服务...
powershell -NoProfile -Command "Get-CimInstance Win32_Process -Filter \"Name='node.exe'\" | Where-Object { $_.CommandLine -like '*vite*' } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"

echo.
echo [完成] 所有服务已停止
echo.
pause
endlocal
