$ErrorActionPreference = "Stop"
Unregister-ScheduledTask -TaskName "PocketPad Windows Companion" -Confirm:$false -ErrorAction SilentlyContinue
$target = Join-Path $env:LOCALAPPDATA "Programs\PocketPad"
if (Test-Path $target) { Remove-Item -LiteralPath $target -Recurse -Force }
Write-Host "PocketPad Companion and its startup task have been removed."
Write-Host "The virtual controller driver is left installed so other apps can continue using it."
