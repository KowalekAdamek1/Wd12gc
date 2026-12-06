@echo off
setlocal
where mvn >nul 2>nul
if errorlevel 1 (
  echo Maven nie jest zainstalowany lub nie ma go w PATH.
  echo Zainstaluj Maven 3.9+ oraz JDK 21, a nastepnie uruchom ponownie.
  pause
  exit /b 1
)
where java >nul 2>nul
if errorlevel 1 (
  echo Nie znaleziono Java. Wymagane JDK 21.
  pause
  exit /b 1
)
call mvn -B clean package
if errorlevel 1 (
  echo Budowanie nie powiodlo sie.
  pause
  exit /b 1
)
echo Gotowe: target\GenCash-2.0.0.jar
pause
