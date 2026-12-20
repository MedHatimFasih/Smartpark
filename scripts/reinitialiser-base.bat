@echo off
setlocal
rem Supprime toute la base smartpark, puis la recree.
set /p REP=Toutes les donnees de la base smartpark seront supprimees. Tapez OUI pour continuer : 
if /i not "%REP%"=="OUI" exit /b 0
cd /d "%~dp0..\database"
set "MYSQL=mysql"
where mysql >nul 2>nul
if errorlevel 1 for /d %%D in ("%ProgramFiles%\MySQL\MySQL Server 8*") do set "MYSQL=%%D\bin\mysql.exe"
echo Mot de passe MySQL (suppression) :
"%MYSQL%" -u root -p < reset.sql
if errorlevel 1 (pause & exit /b 1)
echo Mot de passe MySQL (creation) :
"%MYSQL%" -u root -p --default-character-set=utf8mb4 < install.sql
pause
