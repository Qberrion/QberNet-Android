param(
    [string]$Version = "v26.12.2"
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
$libs = Join-Path $root "app\libs"
New-Item -ItemType Directory -Force $libs | Out-Null

$target = Join-Path $libs "libv2ray.aar"
if (Test-Path $target) {
    $size = (Get-Item $target).Length
    if ($size -gt 1000000) {
        Write-Host "libv2ray.aar already present: $target ($size bytes)"
        exit 0
    }
}

$url = "https://github.com/2dust/AndroidLibXrayLite/releases/download/$Version/libv2ray.aar"
Write-Host "Downloading $url"
Invoke-WebRequest -UseBasicParsing $url -OutFile $target -TimeoutSec 300
Write-Host "Saved $target ($((Get-Item $target).Length) bytes)"
