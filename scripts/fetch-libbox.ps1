param(
    [switch]$Force
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$target = Join-Path $root "app\libs\libbox.aar"
$expected = "2A2B26D0C4DF4499191015EB1859E3FA2235772F358A89C4777BD0E8542F66A3"
$url = "https://github.com/aminnima2/najdivpn-libbox-build/releases/download/libbox-1.12.25/libbox.aar"

if ((Test-Path -LiteralPath $target) -and -not $Force) {
    $current = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash
    if ($current -eq $expected) {
        Write-Host "libbox.aar already present: $target"
        exit 0
    }
    Write-Host "libbox.aar hash mismatch, re-downloading..."
}

New-Item -ItemType Directory -Force -Path (Split-Path -Parent $target) | Out-Null
$temp = "$target.download"
if (Test-Path -LiteralPath $temp) { Remove-Item -LiteralPath $temp -Force }

Write-Host "Downloading libbox.aar..."
& curl.exe -sL --noproxy "*" --max-time 300 -o $temp $url
if ($LASTEXITCODE -ne 0) { throw "curl failed with exit code $LASTEXITCODE" }

$hash = (Get-FileHash -LiteralPath $temp -Algorithm SHA256).Hash
if ($hash -ne $expected) {
    Remove-Item -LiteralPath $temp -Force
    throw "libbox.aar hash mismatch: $hash"
}

Move-Item -LiteralPath $temp -Destination $target -Force
Write-Host "libbox.aar ready: $target"
