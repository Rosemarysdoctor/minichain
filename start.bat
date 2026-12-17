@echo off
title MiniChain 一键启动
setlocal enabledelayedexpansion

set "ROOT=%~dp0"
cd /d "%ROOT%"

echo ============================================================
echo   MiniChain 小商品供应链 ERP+WMS 管理平台 - 一键启动
echo ============================================================
echo.

rem ---------- 检查依赖 ----------
where java >nul 2>nul
if errorlevel 1 (
    echo [错误] 未检测到 Java，请先安装 JDK 21 并配置环境变量
    pause
    exit /b 1
)

rem ---------- 探测 Node.js 路径（系统 PATH 优先，其次 WorkBuddy 自带 node） ----------
set "NODE_CMD="
where node >nul 2>nul
if not errorlevel 1 (
    set "NODE_CMD=node"
) else (
    rem 系统 PATH 里没有 node，尝试 WorkBuddy 自带 node（常见路径）
    if exist "%USERPROFILE%\.workbuddy\binaries\node\versions" (
        for /d %%d in ("%USERPROFILE%\.workbuddy\binaries\node\versions\*") do (
            if exist "%%d\node.exe" set "NODE_CMD=%%d\node.exe"
        )
    )
)

if defined NODE_CMD (
    echo [检查] 已找到 Node.js
) else (
    echo [警告] 未找到 Node.js，前端将无法启动（后端不受影响）
)
echo.

rem ---------- 先清理旧进程，避免端口冲突 / 重复进程 ----------
echo [清理] 停止可能残留的旧进程...
powershell -NoProfile -Command "Get-CimInstance Win32_Process | Where-Object { ($_.Name -eq 'java.exe' -and $_.CommandLine -like '*minichain-*.jar*') -or ($_.Name -eq 'node.exe' -and $_.CommandLine -like '*vite*') } | ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }"
timeout /t 2 /nobreak >nul
echo.

rem ---------- 创建日志目录 ----------
if not exist "%ROOT%logs" mkdir "%ROOT%logs"

rem ---------- 启动后端 6 个微服务 ----------
echo ---------- 后端服务 ----------
rem JWT 密钥：本地开发专用（仅本机调试用，生产环境必须替换为随机密钥并妥善保管）
set "MINICHAIN_JWT_SECRET=local-dev-only-jwt-secret-0123456789-0123456789"

set MODULES=minichain-gateway minichain-user minichain-product minichain-purchase minichain-inventory minichain-report
for %%m in (%MODULES%) do (
    if exist "%%m\target\%%m-1.0.0.jar" (
        echo [启动] %%m ...
        start "%%m" /min cmd /c "cd /d "%ROOT%" && set MINICHAIN_JWT_SECRET=!MINICHAIN_JWT_SECRET! && java -jar %%m\target\%%m-1.0.0.jar > "%ROOT%logs\%%m.log" 2>&1"
    ) else (
        echo [跳过] %%m 未编译（缺少 target\%%m-1.0.0.jar），请先运行 mvn clean install -DskipTests
    )
)

rem ---------- 启动前端 3 端 ----------
echo.
echo ---------- 前端服务 ----------
set FRONTS=web-admin web-supplier web-pda
for %%f in (%FRONTS%) do (
    if exist "frontend\%%f\node_modules" (
        if defined NODE_CMD (
            echo [启动] frontend\%%f ...
            start "frontend-%%f" /min cmd /c "cd /d "%ROOT%frontend\%%f" && "!NODE_CMD!" node_modules\vite\bin\vite.js > "%ROOT%logs\frontend-%%f.log" 2>&1"
        ) else (
            echo [跳过] frontend\%%f 未找到 Node.js（node_modules 已就绪，但缺少 node 可执行文件）
        )
    ) else (
        echo [跳过] frontend\%%f 未安装依赖（缺少 node_modules），请先 npm install
    )
)

echo.
echo ============================================================
echo   正在启动，请稍候约 30-60 秒让服务完成初始化...
echo ============================================================
echo.

rem ---------- 等待并检查各端口是否就绪 ----------
echo [检查] 等待服务启动...
timeout /t 20 /nobreak >nul

set PORTS=8080 8101 8102 8103 8104 8105 5173 5174 5175
set NAMES=网关(8080) user(8101) product(8102) purchase(8103) inventory(8104) report(8105) 管理端(5173) 供应商端(5174) PDA端(5175)
set IDX=0
for %%p in (%PORTS%) do (
    set /a IDX+=1
    set "FOUND="
    for /f "tokens=5" %%a in ('netstat -ano ^| findstr "LISTENING" ^| findstr ":%%p "') do set "FOUND=1"
    if defined FOUND (
        echo   [OK] 端口 %%p 已监听
    ) else (
        echo   [等待] 端口 %%p 尚未就绪
    )
)

echo.
echo ============================================================
echo   启动完成！
echo   后端网关 : http://localhost:8080
echo   管理后台 : http://localhost:5173  (admin / 见 sql\schema.sql 初始化数据)
echo   供应商端 : http://localhost:5174
echo   PDA 端   : http://localhost:5175
echo.
echo   日志目录 : %ROOT%logs\
echo   若某端口显示[等待]，请稍候再刷新，或查看对应日志排查
echo ============================================================
echo.
pause
endlocal
