# Backs up the server, keeps the jar that's installed now, and installs the newly built one.
# Stop the server first. Build first with: mvn -DskipTests clean package
#   .\scripts\release.ps1
param(
    [string]$Server = "$env:USERPROFILE\Desktop\spigot server 26.3",
    [string]$Backups = "$env:USERPROFILE\Desktop\signolegis-backups",
    [string]$Jar = "$PSScriptRoot\..\target\SignolegisRPG-0.5.jar"
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"
if (-not (Test-Path $Jar)) { throw "There's no built jar at $Jar. Run: mvn -DskipTests clean package" }
Assert-ServerStopped $Server

& "$PSScriptRoot\backup.ps1" -Server $Server -Backups $Backups

$installed = Join-Path $Server 'plugins\SignolegisRPG-0.5.jar'
# Running this twice must not replace the saved previous version with the new one.
if ((Test-Path $installed) -and (Get-FileHash $installed).Hash -ne (Get-FileHash $Jar).Hash) {
    Copy-Item $installed (Join-Path $Backups 'previous-SignolegisRPG.jar') -Force
}
Copy-Item $Jar $installed -Force
Write-Host "New version installed. Start the server with run.bat." -ForegroundColor Green
Write-Host "If something is wrong: stop the server and run .\scripts\rollback.ps1"
