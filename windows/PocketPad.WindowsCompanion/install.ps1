# Run once from the extracted PocketPad Companion package.
# This installs the companion for the current Windows user and registers
# an elevated logon task. Windows will ask for administrator approval once.
$ErrorActionPreference = "Stop"

$identity = [Security.Principal.WindowsIdentity]::GetCurrent()
$principalCheck = [Security.Principal.WindowsPrincipal]::new($identity)
if (-not $principalCheck.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) {
    $args = "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`""
    Start-Process -FilePath "powershell.exe" -ArgumentList $args -Verb RunAs
    exit
}

$package = Split-Path -Parent $MyInvocation.MyCommand.Path
$exe = Join-Path $package "PocketPad.WindowsCompanion.exe"
if (-not (Test-Path $exe)) { throw "PocketPad.WindowsCompanion.exe is missing from this folder." }

$target = Join-Path $env:LOCALAPPDATA "Programs\PocketPad"
New-Item -ItemType Directory -Path $target -Force | Out-Null
Get-ChildItem -LiteralPath $package -File | Where-Object {
    $_.Name -notin @("install.ps1", "uninstall.ps1") -and $_.Extension -ne ".pdb"
} | ForEach-Object {
    Copy-Item -LiteralPath $_.FullName -Destination $target -Force
}

$installedExe = Join-Path $target "PocketPad.WindowsCompanion.exe"
$user = [System.Security.Principal.WindowsIdentity]::GetCurrent().Name
$action = New-ScheduledTaskAction -Execute $installedExe -Argument "--tray"
$trigger = New-ScheduledTaskTrigger -AtLogOn -User $user
$principal = New-ScheduledTaskPrincipal -UserId $user -LogonType Interactive -RunLevel Highest
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
$task = New-ScheduledTask -Action $action -Trigger $trigger -Principal $principal -Settings $settings
Register-ScheduledTask -TaskName "PocketPad Windows Companion" -InputObject $task -Force | Out-Null
Start-ScheduledTask -TaskName "PocketPad Windows Companion"

Write-Host "PocketPad Companion installed. It starts at sign-in and runs in the system tray."
