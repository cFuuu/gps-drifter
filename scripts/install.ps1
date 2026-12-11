<#
Builds the debug APK, installs it on the connected phone and launches it.
Run after: . .\scripts\env.ps1   (sets JAVA_HOME / ANDROID_HOME for this terminal)
#>
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

$adb = Join-Path $env:ANDROID_HOME 'platform-tools\adb.exe'
if (-not (Test-Path $adb)) { throw "adb not found at $adb. Run '. .\scripts\env.ps1' first." }

& "$root\gradlew.bat" :app:assembleDebug --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Build failed.' }

$devices = (& $adb devices) | Select-String '\tdevice$'
if (-not $devices) { throw "No authorized device. Connect the phone, enable USB debugging and accept the prompt." }

$apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
& $adb install -r $apk
if ($LASTEXITCODE -ne 0) { throw 'Install failed.' }
& $adb shell am start -n io.github.cfuuu.gpsdrifter/.MainActivity
