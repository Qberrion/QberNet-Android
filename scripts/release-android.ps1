param(
    [string]$Version,
    [string]$Notes = "",
    [switch]$NoBuild,
    [switch]$NoPublish
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $root "app\build.gradle.kts"
$repo = "Qberrion/QberNet-Android"

if (-not $Version) {
    $match = Select-String -LiteralPath $gradleFile -Pattern 'versionName\s*=\s*"([^"]+)"'
    if (-not $match) { throw "versionName not found in $gradleFile" }
    $Version = $match.Matches[0].Groups[1].Value
}
$Version = $Version.TrimStart("v")

$versionMatch = Select-String -LiteralPath $gradleFile -Pattern 'versionName\s*=\s*"([^"]+)"'
if (-not $versionMatch -or $versionMatch.Matches[0].Groups[1].Value -ne $Version) {
    throw "app/build.gradle.kts versionName is not $Version"
}

if (-not $env:JAVA_HOME) {
    $candidate = "W:\android-tools\jdk\jdk-17.0.21.1+2"
    if (Test-Path $candidate) { $env:JAVA_HOME = $candidate }
}
if (-not $env:JAVA_HOME) { throw "JAVA_HOME is not set" }

& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot "fetch-libbox.ps1")
if ($LASTEXITCODE -ne 0) { throw "fetch-libbox.ps1 failed" }

if (-not $NoBuild) {
    Push-Location $root
    try {
        Write-Host "Building QberNet Android $Version..."
        & .\gradlew.bat :app:assembleRelease --no-daemon
        if ($LASTEXITCODE -ne 0) { throw "Android release build failed" }
    } finally {
        Pop-Location
    }
}

$apkSource = Join-Path $root "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path -LiteralPath $apkSource)) {
    throw "Release APK not found: $apkSource"
}

$outputDir = Join-Path $root "dist"
New-Item -ItemType Directory -Force -Path $outputDir | Out-Null
$apkName = "QberNet-Android-$Version.apk"
$apkPath = Join-Path $outputDir $apkName
Copy-Item -LiteralPath $apkSource -Destination $apkPath -Force
$hash = (Get-FileHash -LiteralPath $apkPath -Algorithm SHA256).Hash

$tag = "v$Version"
$apkUrl = "https://github.com/$repo/releases/download/$tag/$apkName"
$notesText = if ($Notes) { $Notes } else { "QberNet Android $Version" }

$latest = [ordered]@{
    version = $Version
    notes = $notesText
    pub_date = (Get-Date).ToUniversalTime().ToString("yyyy-MM-ddTHH:mm:ssZ")
    apk = $apkUrl
    sha256 = $hash
} | ConvertTo-Json -Depth 4

$latestPath = Join-Path $outputDir "android-latest.json"
[System.IO.File]::WriteAllText(
    $latestPath,
    $latest,
    (New-Object System.Text.UTF8Encoding($false))
)

Write-Host ""
Write-Host "APK:    $apkPath"
Write-Host "SHA256: $hash"
Write-Host "JSON:   $latestPath"

if ($NoPublish) {
    Write-Host "Publish skipped."
    exit 0
}

$ErrorActionPreference = "Continue"
& gh release view $tag --repo $repo --json tagName 2>$null | Out-Null
$releaseExists = $LASTEXITCODE -eq 0
$ErrorActionPreference = "Stop"

if ($releaseExists) {
    Write-Host "Release $tag exists, uploading Android APK..."
    & gh release upload $tag --repo $repo --clobber $apkPath $latestPath
    if ($LASTEXITCODE -ne 0) { throw "gh release upload failed" }
} else {
    Write-Host "Creating release $tag with Android APK..."
    & gh release create $tag --repo $repo --title "QberNet Android $Version" --notes $notesText --latest $apkPath $latestPath
    if ($LASTEXITCODE -ne 0) { throw "gh release create failed" }
}

$desktop = [Environment]::GetFolderPath("Desktop")
if ($desktop -and (Test-Path $desktop)) {
    Copy-Item -LiteralPath $apkPath -Destination (Join-Path $desktop $apkName) -Force
    Write-Host "Desktop copy: $(Join-Path $desktop $apkName)"
}

Write-Host ""
Write-Host "Released QberNet Android $Version"
