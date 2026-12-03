$ErrorActionPreference = 'Stop'
$base = "$env:USERPROFILE\.local\android-build"
$env:JAVA_HOME = "$base\jdk-17"
$env:ANDROID_HOME = "$base\android-sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$gradleBat = "$base\gradle-8.7\bin\gradle.bat"

if (-not (Test-Path "$env:JAVA_HOME\bin\java.exe")) { throw "Missing portable JDK at $env:JAVA_HOME" }
if (-not (Test-Path $gradleBat)) { throw "Missing portable Gradle at $gradleBat" }

Push-Location $PSScriptRoot
try {
    & $gradleBat testDebugUnitTest assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    Copy-Item -Force "app\build\outputs\apk\debug\app-debug.apk" "SCAUSchedule-v1.2.1.apk"
    Write-Output "Build succeeded: $PSScriptRoot\SCAUSchedule-v1.2.1.apk"
} finally {
    Pop-Location
}
