@echo off
rem Console de testes do Gestor de Materias (provisorio; NAO e a interface definitiva).
rem Na primeira vez o Gradle baixa o Java e as bibliotecas; demora alguns minutos.
setlocal
cd /d "%~dp0"
echo Preparando o console de testes...
call gradlew.bat -q --console=plain prepararConsole
if errorlevel 1 (
  echo.
  echo Falha ao preparar o console. Copie as mensagens acima e envie ao Claude.
  pause
  exit /b 1
)
cls
call build\console\iniciar.bat
echo.
pause
