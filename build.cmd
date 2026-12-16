@echo off
setlocal
set "BASE=%USERPROFILE%\.local\android-build"
set "JAVA_HOME=%BASE%\jdk-17"
set "ANDROID_HOME=%BASE%\android-sdk"
set "ANDROID_SDK_ROOT=%ANDROID_HOME%"
set "GRADLE_BAT=%BASE%\gradle-8.7\bin\gradle.bat"

set "PROJ_DIR=%~dp0"
if "%PROJ_DIR:~-1%"=="\" set "PROJ_DIR=%PROJ_DIR:~0,-1%"
set "MAP_DRIVE="
for %%D in (X Y Z W V U T S) do (
    if not exist "%%D:\" (
        set "MAP_DRIVE=%%D:"
        goto :found_drive
    )
)
echo No free drive letter for subst
exit /b 1

:found_drive
subst %MAP_DRIVE% "%PROJ_DIR%"
if errorlevel 1 exit /b 1
pushd "%MAP_DRIVE%\"
call "%GRADLE_BAT%" testDebugUnitTest assembleDebug --no-daemon
set "BUILD_ERR=%ERRORLEVEL%"
if %BUILD_ERR% equ 0 (
    copy /Y "app\build\outputs\apk\debug\app-debug.apk" "SCAUSchedule-v1.2.2.apk" >nul
)
popd
subst %MAP_DRIVE% /D >nul
if not %BUILD_ERR% equ 0 exit /b %BUILD_ERR%

echo Build succeeded: %~dp0SCAUSchedule-v1.2.2.apk
endlocal
