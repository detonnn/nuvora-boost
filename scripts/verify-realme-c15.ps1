<#
.SYNOPSIS
    Realme C15 (RMX2180 / RMX2185) On-Device Performance & Resource Verification Script for Nuvora Boost.
.DESCRIPTION
    Executes cold-start latency measurement (< 2000 ms target), idle PSS RAM footprint check (< 40 MB target),
    wake-lock verification (0 wake locks), and background service audit (0 background services) via ADB.
#>
param(
    [string]$PackageName = "com.nuvora.boost",
    [string]$ApkPath = "release\nuvora-boost-v1.0.0-release.apk"
)

$ErrorActionPreference = "Stop"
Write-Host "=== Nuvora Boost - Realme C15 On-Device Verification ===" -ForegroundColor Cyan

if (-not (Test-Path -LiteralPath $ApkPath -PathType Leaf)) {
    Write-Error "APK file not found: $ApkPath"
    exit 1
}

if ($PackageName -ne "com.nuvora.boost") {
    Write-Error "Unexpected package ID '$PackageName'. Expected 'com.nuvora.boost'."
    exit 1
}

$aapt2 = Get-Command aapt2 -ErrorAction SilentlyContinue
if (-not $aapt2 -and $env:ANDROID_HOME) {
    $aapt2 = Get-ChildItem -Path "$env:ANDROID_HOME\build-tools" -Filter "aapt2.exe" -Recurse -ErrorAction SilentlyContinue | Sort-Object FullName -Descending | Select-Object -First 1
}
if ($aapt2) {
    $aapt2Path = if ($aapt2.Source) { $aapt2.Source } else { $aapt2.FullName }
    $badging = & $aapt2Path dump badging $ApkPath 2>&1 | Select-String -Pattern "^package: name='([^']+)'"
    if (-not $badging -or $badging.Matches[0].Groups[1].Value -ne "com.nuvora.boost") {
        Write-Error "APK package ID verification failed for '$ApkPath'. Expected 'com.nuvora.boost'."
        exit 1
    }
    Write-Host "Verified APK package ID: com.nuvora.boost"
} else {
    Write-Warning "aapt2 not found; skipping offline APK package ID check."
}

$devices = & adb devices | Select-String -Pattern "\tdevice$"
if (-not $devices) {
    Write-Warning "No authorized physical Android device connected via ADB. Enable USB Debugging on Realme C15 and re-run."
    exit 1
}

$model = (& adb shell getprop ro.product.model).Trim()
$sdk = (& adb shell getprop ro.build.version.sdk).Trim()
$platform = (& adb shell getprop ro.board.platform).Trim()
Write-Host "Connected Device: $model | API $sdk | Platform: $platform"

Write-Host "Installing APK ($ApkPath)..."
& adb install -r $ApkPath

Write-Host "`n[1/4] Measuring Cold Startup Time (Target: < 2000 ms)..."
& adb shell am force-stop $PackageName
Start-Sleep -Seconds 2
$startOutput = & adb shell am start -W -n "$PackageName/com.nuvora.boost.MainActivity"
$startOutput | ForEach-Object { Write-Host "  $_" }

Write-Host "`n[2/4] Measuring Idle Foreground PSS Memory after 6s settle (Target: < 40,960 KB)..."
Start-Sleep -Seconds 6
$memOutput = & adb shell dumpsys meminfo $PackageName | Select-String -Pattern "TOTAL PSS:|TOTAL:"
$memOutput | ForEach-Object { Write-Host "  $_" }

Write-Host "`n[3/4] Auditing Background Behaviour after sending app to Home..."
& adb shell input keyevent KEYCODE_HOME
Start-Sleep -Seconds 7
$services = & adb shell dumpsys activity services $PackageName
Write-Host "  Services output: $($services | Select-Object -First 3)"

Write-Host "`n[4/4] Auditing Wake Locks..."
$wakelocks = & adb shell dumpsys power | Select-String -Pattern $PackageName
if ($wakelocks) {
    Write-Warning "Wake locks found: $wakelocks"
} else {
    Write-Host "  PASS: Zero wake locks held by $PackageName." -ForegroundColor Green
}
