@echo off
setlocal EnableExtensions
pushd "%~dp0" || exit /b 1
title Protocola - Gerar instalador Windows
if not exist "gradlew.bat" goto :erro
if not exist "empacotamento\icone\protocola.ico" goto :erro
if defined JAVA_HOME set "PATH=%JAVA_HOME%\bin;%PATH%"
where java.exe >nul 2>&1 || goto :java
where candle.exe >nul 2>&1 && where light.exe >nul 2>&1 && goto :gerar
where wix.exe >nul 2>&1 && goto :gerar
for /d %%D in ("%ProgramFiles(x86)%\WiX Toolset v3*") do if exist "%%~fD\bin\candle.exe" if exist "%%~fD\bin\light.exe" set "PATH=%%~fD\bin;%PATH%"
where candle.exe >nul 2>&1 || goto :wix
where light.exe >nul 2>&1 || goto :wix
:gerar
echo Executando testes de protocolo e selo...
call gradlew.bat --no-daemon test --tests "*RetesteIndependenteTest" --tests "*SeloSqliteTest" --tests "*GeradorDeSeloPdfBoxTest" > gerar-msi.log 2>&1
if errorlevel 1 goto :erro
echo Gerando o instalador com Java embutido...
call gradlew.bat --no-daemon instalador --rerun-tasks >> gerar-msi.log 2>&1
if errorlevel 1 goto :erro
powershell.exe -NoProfile -Command "$ErrorActionPreference='Stop'; $msi=@(Get-ChildItem -LiteralPath 'build\instalador' -Filter '*.msi' -File); if($msi.Count -ne 1){throw 'Esperado um MSI'}; $wi=New-Object -ComObject WindowsInstaller.Installer; $db=$wi.OpenDatabase($msi[0].FullName,0); $view=$db.OpenView('SELECT Property, Value FROM Property'); $view.Execute(); $p=@{}; while($row=$view.Fetch()){ $p[$row.StringData(1)]=$row.StringData(2) }; if($p.ProductName -ne 'Protocola' -or $p.ProductVersion -ne '0.0.2' -or $p.UpgradeCode.Trim('{}') -ne 'df1ef09b-65e5-4fe9-94e5-b778c4584926'){throw 'Identidade ou versao do MSI inesperada'}; $h=Get-FileHash -LiteralPath $msi[0].FullName -Algorithm SHA256; Set-Content -LiteralPath ($msi[0].FullName+'.sha256') -Encoding ASCII -Value ($h.Hash+'  '+$msi[0].Name); Write-Host $msi[0].FullName; Write-Host $h.Hash" >> gerar-msi.log 2>&1
if errorlevel 1 goto :erro
echo MSI 0.0.2 gerado e conferido. A instalacao ainda precisa ser testada.
start "" explorer.exe "%CD%\build\instalador"
popd
pause
exit /b 0
:java
echo Instale o JDK 25 x64 e configure JAVA_HOME antes de continuar.
goto :falha
:wix
echo WiX Toolset ausente. Configure o PATH com as ferramentas WiX para jpackage.
goto :falha
:erro
echo Falha ao gerar ou verificar o MSI. Confira a pasta do projeto e o arquivo gerar-msi.log.
if exist gerar-msi.log powershell.exe -NoProfile -Command "Get-Content -LiteralPath 'gerar-msi.log' -Tail 18"
:falha
popd
pause
exit /b 1
