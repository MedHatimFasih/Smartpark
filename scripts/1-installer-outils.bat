@echo off
rem Installe les outils manquants avec winget (Windows 10 / 11).
where winget >nul 2>nul || (echo winget est introuvable. Installez les outils a la main : voir README.md & pause & exit /b 1)
echo === JDK 17 ===
winget install --id EclipseAdoptium.Temurin.17.JDK -e
echo === Git ===
where git >nul 2>nul || winget install --id Git.Git -e
echo === Mosquitto (broker MQTT) ===
winget install --id EclipseFoundation.Mosquitto -e
echo.
echo Payara 6 et les bibliotheques Java seront telecharges par Maven au premier lancement.
echo MySQL 8 et IntelliJ IDEA doivent deja etre installes.
pause
