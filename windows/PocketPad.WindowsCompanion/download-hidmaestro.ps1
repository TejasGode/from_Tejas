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

Write-Host "Downloading the official HIDMaestro $Version x64 SDK..."
Invoke-WebRequest -Uri $url -OutFile $zip

$expected = "3ad70c8e93a8984eb340faab3cbc72549432971cb8677b9c5eae5faa51a15f36"
if ($Version -eq "v2.4.2") {
    $actual = (Get-FileHash -Path $zip -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($actual -ne $expected) {
        throw "HIDMaestro release hash mismatch. Expected $expected, received $actual."
    }
}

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

Write-Host "HIDMaestro SDK verified and copied to $lib"
