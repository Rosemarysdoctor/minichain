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

where node >nul 2>nul
if errorlevel 1 (
    echo [警告] 未检测到 Node.js，前端将无法启动
)

echo [检查] 环境就绪，开始启动服务...
echo.

rem ---------- 启动后端 6 个微服务 ----------
echo ---------- 后端服务 ----------
rem JWT 密钥：本地开发专用（仅本机调试用，生产环境必须替换为随机密钥并妥善保管）
rem 从环境变量注入，避免硬编码进源码/yml；common 的 JwtTokenVerifier 与 user 的 JwtConfig 共用此密钥
set "MINICHAIN_JWT_SECRET=local-dev-only-jwt-secret-0123456789-0123456789"
set MODULES=minichain-gateway minichain-user minichain-product minichain-purchase minichain-inventory minichain-report
for %%m in (%MODULES%) do (
    if exist "%%m\target\%%m-1.0.0.jar" (
        echo [启动] %%m ...
        start "%%m" /min cmd /c "cd /d "%ROOT%" && set MINICHAIN_JWT_SECRET=!MINICHAIN_JWT_SECRET! && java -jar %%m\target\%%m-1.0.0.jar"
    ) else (
        echo [跳过] %%m 未编译（缺少 target\%%m-1.0.0.jar），请先运行 scripts\build.sh 或 mvn install
    )
)

rem ---------- 启动前端 3 端 ----------
echo.
echo ---------- 前端服务 ----------
set FRONTS=web-admin web-supplier web-pda
for %%f in (%FRONTS%) do (
    if exist "frontend\%%f\node_modules" (
        echo [启动] frontend\%%f ...
        start "frontend-%%f" /min cmd /c "cd /d "%ROOT%frontend\%%f" && node node_modules\vite\bin\vite.js"
    ) else (
        echo [跳过] frontend\%%f 未安装依赖（缺少 node_modules），请先 npm install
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
echo   各服务在独立窗口中运行，关闭对应窗口即停止该服务
echo ============================================================
echo.
pause
endlocal
