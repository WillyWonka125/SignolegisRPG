# Puts back the jar that was installed before the last release.ps1. Player progress is kept. Stop the server first.
#   .\scripts\rollback.ps1
param(
    [string]$Server = "$env:USERPROFILE\Desktop\spigot server 26.3",
    [string]$Backups = "$env:USERPROFILE\Desktop\signolegis-backups"
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"
$previous = Join-Path $Backups 'previous-SignolegisRPG.jar'
if (-not (Test-Path $previous)) { throw "There's no previous jar saved at $previous" }
Assert-ServerStopped $Server
Copy-Item $previous (Join-Path $Server 'plugins\SignolegisRPG-0.5.jar') -Force
Write-Host "The previous version is back. Start the server with run.bat." -ForegroundColor Green
