@echo off
chcp 65001 >nul
rem ============================================================
rem  slowq 一行命令演示：分析内置示例 MySQL 慢日志
rem  前置：mvn 与 java（JDK 8）在 PATH 上
rem ============================================================
setlocal
set "ROOT=%~dp0.."
cd /d "%ROOT%"

call mvn -B -q -pl slowq-cli,slowq-input-mysql,slowq-core -am package -DskipTests
if errorlevel 1 exit /b 1

echo.
echo ==== 文本报告 ====
java -Dfile.encoding=UTF-8 -cp "slowq-cli\target\classes;slowq-input-mysql\target\classes;slowq-core\target\classes" ^
  io.github.slowq.cli.Main slowq-samples\src\main\resources\samples\mysql-slow.log --top 5

echo.
echo ==== JSON ====
java -Dfile.encoding=UTF-8 -cp "slowq-cli\target\classes;slowq-input-mysql\target\classes;slowq-core\target\classes" ^
  io.github.slowq.cli.Main slowq-samples\src\main\resources\samples\mysql-slow.log --json