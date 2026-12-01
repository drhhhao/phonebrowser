param(
    [switch]$BuildApk,
    [switch]$RerunTests
)

$ErrorActionPreference = "Stop"
Set-Location (Split-Path -Parent $PSScriptRoot)

Write-Host "==> [1/3] 安全红线检查（防止敏感配置与密钥误入库）..." -ForegroundColor Cyan
if (Test-Path .git) {
    $staged = git diff --cached --name-only
    $forbidden = $staged | Where-Object { $_ -match '(^|[\\/])(local\.properties|keystore\.properties|secrets\.properties|.*\.(jks|keystore))$' }
    if ($forbidden) {
        Write-Error "阻断：发现敏感本地配置或签名文件处于暂存区: $($forbidden -join ', ')"
        exit 1
    }
}

Write-Host "==> [2/3] 运行全量单元测试门禁 (testDebugUnitTest)..." -ForegroundColor Cyan
$gradleArgs = @("testDebugUnitTest")
if ($RerunTests) {
    $gradleArgs += "--rerun-tasks"
}
& .\gradlew.bat @gradleArgs
if ($LASTEXITCODE -ne 0) {
    Write-Error "阻断：单元测试未通过，请先修复失败用例。"
    exit $LASTEXITCODE
}

if ($BuildApk) {
    Write-Host "==> [3/3] 构建 Debug 安装包 (assembleDebug)..." -ForegroundColor Cyan
    & .\gradlew.bat assembleDebug
    if ($LASTEXITCODE -ne 0) {
        Write-Error "阻断：Debug APK 编译失败。"
        exit $LASTEXITCODE
    }
} else {
    Write-Host "==> [3/3] 跳过 APK 打包（如需连同编译 APK 请加参数 -BuildApk）。" -ForegroundColor DarkGray
}

Write-Host "`n[PASS] 工程门禁自检全部通过！" -ForegroundColor Green
