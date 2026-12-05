@echo off
rem Uso: executar.bat [benchmark [opcoes] ^| contar arquivo palavra ^| gui]
cd /d "%~dp0"
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 --release 11 -cp lib\jocl-2.0.4.jar -d out src\paralelismo\*.java
if errorlevel 1 goto fim
java -cp "out;lib\jocl-2.0.4.jar" paralelismo.Main %*
:fim
pause
