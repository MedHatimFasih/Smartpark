@echo off
setlocal
rem Cree la base smartpark, les 33 tables, une vue et le jeu d'essai.
cd /d "%~dp0..\database"
set "MYSQL=mysql"
where mysql >nul 2>nul
if errorlevel 1 for /d %%D in ("%ProgramFiles%\MySQL\MySQL Server 8*") do set "MYSQL=%%D\bin\mysql.exe"
echo Tapez votre mot de passe MySQL (utilisateur root) :
"%MYSQL%" -u root -p --default-character-set=utf8mb4 < install.sql
if errorlevel 1 (echo ECHEC. Lisez le message ci-dessus. Si la base existe deja, lancez reinitialiser-base.bat) else (echo Base smartpark prete.)
pause
