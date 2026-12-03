@echo off
setlocal
set "BASE=%USERPROFILE%\.local\android-build"
set "JAVA_HOME=%BASE%\jdk-17"
set "ANDROID_HOME=%BASE%\android-sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "GRADLE_BAT=%BASE%\gradle-8.7\bin\gradle.bat"

cd /d "%~dp0"
call "%GRADLE_BAT%" testDebugUnitTest assembleDebug --no-daemon
if errorlevel 1 exit /b %errorlevel%

copy /Y "app\build\outputs\apk\debug\app-debug.apk" "SCAUSchedule-v1.2.1.apk" >nul
echo Build succeeded: %~dp0SCAUSchedule-v1.2.1.apk
endlocal
