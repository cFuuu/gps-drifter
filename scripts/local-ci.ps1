# 地端 CI：依序跑靜態檢查 → 單元測試 → 打包，與 .github/workflows/ci.yml 同一組任務。
# 用法：pwsh -File scripts/local-ci.ps1 [--clean]
#   --clean  先執行 gradlew clean（預設保留建置快取與 Daemon）
# 任一步失敗即中斷，完整日誌寫入 .ci-error.log，終端機只印最後 30 行。
$ErrorActionPreference = 'Stop'
$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

# 未設定 JDK 時載入專案內的工具鏈（不輸出 env.ps1 的訊息）
if (-not $env:JAVA_HOME -and (Test-Path "$Root\.toolchain\jdk-17")) {
    . "$PSScriptRoot\env.ps1" 6>$null
}

$ErrorLog = Join-Path $Root '.ci-error.log'
$StepLog = Join-Path $Root 'build\local-ci-step.log'
New-Item -ItemType Directory -Force (Split-Path $StepLog) | Out-Null
Remove-Item $ErrorLog -ErrorAction SilentlyContinue

$Gradle = if ($IsWindows -or $env:OS -eq 'Windows_NT') { Join-Path $Root 'gradlew.bat' } else { Join-Path $Root 'gradlew' }

$Steps = [System.Collections.Generic.List[object]]::new()
if ($args -contains '--clean') { $Steps.Add(@{ Name = 'Clean'; Tasks = @('clean') }) }
$Steps.Add(@{ Name = 'Static checks'; Tasks = @('ktlintCheck', 'detekt', ':app:lintDebug') })
$Steps.Add(@{ Name = 'Unit tests'; Tasks = @(':core:simulation:test', ':app:testDebugUnitTest') })
$Steps.Add(@{ Name = 'Assemble'; Tasks = @(':app:assembleDebug') })

$Total = [System.Diagnostics.Stopwatch]::StartNew()
foreach ($Step in $Steps) {
    $Timer = [System.Diagnostics.Stopwatch]::StartNew()
    # 完整輸出只進日誌檔，終端機保持簡潔
    & $Gradle @($Step.Tasks) --console=plain *> $StepLog
    $Code = $LASTEXITCODE
    $Elapsed = '{0,6:N1}s' -f $Timer.Elapsed.TotalSeconds
    if ($Code -ne 0) {
        Write-Host ("[FAIL] {0,-14} {1}" -f $Step.Name, $Elapsed) -ForegroundColor Red
        "# local-ci 失敗步驟：$($Step.Name)（gradlew $($Step.Tasks -join ' ')）" | Set-Content $ErrorLog -Encoding utf8
        Get-Content $StepLog | Add-Content $ErrorLog -Encoding utf8
        Write-Host "`n---- .ci-error.log 最後 30 行 ----" -ForegroundColor DarkGray
        Get-Content $ErrorLog -Tail 30 | Write-Host
        Write-Host "----`n完整日誌：.ci-error.log；可輸入 /fix-ci 讓 Claude 修復。" -ForegroundColor Yellow
        exit $Code
    }
    Write-Host ("[PASS] {0,-14} {1}" -f $Step.Name, $Elapsed) -ForegroundColor Green
}
Remove-Item $StepLog -ErrorAction SilentlyContinue
Write-Host ("Local CI passed in {0:N1}s" -f $Total.Elapsed.TotalSeconds) -ForegroundColor Green
exit 0
