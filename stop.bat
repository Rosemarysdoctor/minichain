@echo off
title MiniChain 停止服务
setlocal

echo ============================================================
echo   MiniChain 停止所有服务
echo ============================================================
echo.

echo [停止] 后端服务...
for %%m in (minichain-gateway minichain-user minichain-product minichain-purchase minichain-inventory minichain-report) do (
    taskkill /f /im "%%m" /fi "WINDOWTITLE eq %%m*" >nul 2>nul
)
taskkill /f /fi "WINDOWTITLE eq minichain-*" >nul 2>nul

echo [停止] 前端服务...
taskkill /f /fi "WINDOWTITLE eq frontend-*" >nul 2>nul

rem 兜底：按 java 进程对应的 jar 停止
echo [停止] 残留 Java 进程...
for %%m in (minichain-gateway minichain-user minichain-product minichain-purchase minichain-inventory minichain-report) do (
    for /f "tokens=1" %%p in ('wmic process where "name='java.exe' and commandline like '%%-%%m%%'" get processid 2^>nul ^| findstr /r /c:"[0-9]"') do (
        taskkill /f /pid %%p >nul 2>nul
    )
)

echo.
echo [完成] 所有服务已停止
echo.
pause
endlocal
