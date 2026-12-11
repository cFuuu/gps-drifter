<#
.SYNOPSIS
  Downloads JDK 17 and the Android SDK into <repo>/.toolchain (git-ignored).
  Does not touch system PATH, JAVA_HOME, or registry. Safe to re-run.

.PARAMETER PlatformPkg
  SDK platform package id (One UI 9 = Android 17 = API 37; 37.2 is required by current Compose libs).
.PARAMETER BuildTools
  Build-tools version.
#>
[CmdletBinding()]
param(
    [string]$PlatformPkg = "android-37.2",
    [string]$BuildTools  = "37.0.0"
)

$ErrorActionPreference = "Stop"
$ProgressPreference = "SilentlyContinue"   # much faster Invoke-WebRequest

$Root      = Split-Path -Parent $PSScriptRoot
$Toolchain = Join-Path $Root ".toolchain"
$JdkDir    = Join-Path $Toolchain "jdk-17"
$SdkDir    = Join-Path $Toolchain "android-sdk"
$Downloads = Join-Path $Toolchain "downloads"

# Pinned artifacts (checksums verified after download)
$JdkUrl    = "https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip"
$JdkSha256 = "364901796b376c427b4a0ff1caebc7ed37c0b055d6a1846b2e2258fc3b166683"
$CmdUrl    = "https://dl.google.com/android/repository/commandlinetools-win-17093898_latest.zip"
$CmdSha1   = "967ec3b35648fec8bb5720e2745b04073767a1ce"

New-Item -ItemType Directory -Force $Toolchain, $Downloads | Out-Null

function Get-Verified($Url, $File, $Algo, $Expected) {
    if (-not (Test-Path $File)) {
        Write-Host "Downloading $(Split-Path -Leaf $File) ..."
        Invoke-WebRequest -Uri $Url -OutFile $File
    }
    $actual = (Get-FileHash $File -Algorithm $Algo).Hash
    if ($actual -ne $Expected.ToUpper()) {
        Remove-Item $File -Force
        throw "$Algo mismatch for $File (expected $Expected, got $actual). Deleted; re-run."
    }
}

# ---- JDK 17 ----
if (-not (Test-Path (Join-Path $JdkDir "bin\java.exe"))) {
    $zip = Join-Path $Downloads "jdk17.zip"
    Get-Verified $JdkUrl $zip "SHA256" $JdkSha256
    $tmp = Join-Path $Toolchain "jdk-extract"
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
    Expand-Archive $zip $tmp
    $inner = Get-ChildItem $tmp -Directory | Select-Object -First 1
    if (Test-Path $JdkDir) { Remove-Item $JdkDir -Recurse -Force }
    Move-Item $inner.FullName $JdkDir
    Remove-Item $tmp -Recurse -Force
}
Write-Host "JDK:  $JdkDir"

# ---- Android command-line tools ----
$sdkmanager = Join-Path $SdkDir "cmdline-tools\latest\bin\sdkmanager.bat"
if (-not (Test-Path $sdkmanager)) {
    $zip = Join-Path $Downloads "cmdline-tools.zip"
    Get-Verified $CmdUrl $zip "SHA1" $CmdSha1
    $tmp = Join-Path $Toolchain "cmd-extract"
    if (Test-Path $tmp) { Remove-Item $tmp -Recurse -Force }
    Expand-Archive $zip $tmp
    $dest = Join-Path $SdkDir "cmdline-tools"
    New-Item -ItemType Directory -Force $dest | Out-Null
    Move-Item (Join-Path $tmp "cmdline-tools") (Join-Path $dest "latest")
    Remove-Item $tmp -Recurse -Force
}

# Use this JDK only for this script's process
$env:JAVA_HOME = $JdkDir
$env:Path = "$JdkDir\bin;$env:Path"
$env:ANDROID_HOME = $SdkDir

# ---- Install SDK packages (pinned; update here when bumping compileSdk) ----
# sdkmanager prints a deprecation warning on stderr; don't treat that as failure.
$ErrorActionPreference = "Continue"
Write-Host "Accepting Android SDK licenses (running this script = you accept Google's SDK terms) ..."
("y`n" * 30) | & $sdkmanager --sdk_root=$SdkDir --licenses 2>&1 | Out-Null

Write-Host "Installing platform-tools, platform $PlatformPkg, build-tools $BuildTools ..."
& $sdkmanager --sdk_root=$SdkDir "platform-tools" "platforms/$PlatformPkg" "build-tools/$BuildTools" 2>&1 |
    ForEach-Object { "$_" }
if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed (exit $LASTEXITCODE)" }
$ErrorActionPreference = "Stop"

foreach ($p in @("platform-tools\adb.exe", "platforms\$PlatformPkg", "build-tools\$BuildTools")) {
    if (-not (Test-Path (Join-Path $SdkDir $p))) { throw "Missing after install: $p" }
}

Write-Host ""
Write-Host "Done."
Write-Host "  JAVA_HOME    = $JdkDir"
Write-Host "  ANDROID_HOME = $SdkDir"
Write-Host "  platform     = $PlatformPkg, build-tools $BuildTools"
Write-Host "Next: . .\scripts\env.ps1"
