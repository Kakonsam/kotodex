@echo off
chcp 65001 >nul
cd /d "%~dp0"

if "%JAVA_HOME%"=="" if exist "%ProgramFiles%\Android\Android Studio\jbr\bin\java.exe" set "JAVA_HOME=%ProgramFiles%\Android\Android Studio\jbr"
if "%ANDROID_HOME%"=="" set "ANDROID_HOME=%LOCALAPPDATA%\Android\Sdk"

if not exist "%ANDROID_HOME%" (
  echo Не найден Android SDK. Установите Android Studio: https://developer.android.com/studio
  pause
  exit /b 1
)

set "SDK=%ANDROID_HOME:\=/%"
echo sdk.dir=%SDK%> local.properties

echo Сборка Котодекса... (первый раз 5-10 минут)
call gradlew.bat assembleRelease
if errorlevel 1 (
  echo Сборка не удалась.
  pause
  exit /b 1
)

copy /y "app\build\outputs\apk\release\app-release.apk" "Kotodex.apk" >nul
echo.
echo Готово! Файл Kotodex.apk лежит в этой папке.
pause
