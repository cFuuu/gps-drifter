# Dot-source this in a terminal:  . .\scripts\env.ps1
# Sets JAVA_HOME / ANDROID_HOME for the CURRENT session only (nothing persisted).
$Root = Split-Path -Parent $PSScriptRoot
$env:JAVA_HOME = Join-Path $Root ".toolchain\jdk-17"
$env:ANDROID_HOME = Join-Path $Root ".toolchain\android-sdk"
$env:ANDROID_SDK_ROOT = $env:ANDROID_HOME
$env:Path = "$env:JAVA_HOME\bin;$env:ANDROID_HOME\platform-tools;$env:Path"
Write-Host "JAVA_HOME    = $env:JAVA_HOME"
Write-Host "ANDROID_HOME = $env:ANDROID_HOME"
