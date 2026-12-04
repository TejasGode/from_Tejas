param(
    [string]$Version = "v2.4.2"
)

$ErrorActionPreference = "Stop"
$project = Split-Path -Parent $MyInvocation.MyCommand.Path
$lib = Join-Path $project "lib"
New-Item -ItemType Directory -Force -Path $lib | Out-Null

$zip = Join-Path $env:TEMP "HIDMaestro-$Version.zip"
$extract = Join-Path $env:TEMP "HIDMaestro-$Version"

$url = "https://github.com/hifihedgehog/HIDMaestro/releases/download/$Version/HIDMaestro-$Version.zip"
Write-Host "Downloading the official HIDMaestro $Version SDK..."
Invoke-WebRequest -Uri $url -OutFile $zip
if (Test-Path $extract) { Remove-Item $extract -Recurse -Force }
Expand-Archive -Path $zip -DestinationPath $extract -Force

$dll = Get-ChildItem -Path $extract -Filter "HIDMaestro.Core.dll" -Recurse |
    Select-Object -First 1
if (-not $dll) { throw "HIDMaestro.Core.dll was not found in the official release archive." }
Copy-Item $dll.FullName (Join-Path $lib "HIDMaestro.Core.dll") -Force

$license = Get-ChildItem -Path $extract -Filter "LICENSE" -Recurse |
    Select-Object -First 1
if ($license) {
    Copy-Item $license.FullName (Join-Path $project "THIRD-PARTY-LICENSE-HIDMaestro.txt") -Force
}

Write-Host "HIDMaestro SDK installed to $lib"
