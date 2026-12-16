# Puts the server's worlds, plugins and settings back to how they were in a backup. Stop the server first.
# Everything that happened after that backup is undone.
#   .\scripts\restore.ps1                  the newest backup
#   .\scripts\restore.ps1 -From "C:\...\backup-2026-12-16_10-30-00"
param(
    [string]$From,
    [string]$Server = "$env:USERPROFILE\Desktop\spigot server 26.3",
    [string]$Backups = "$env:USERPROFILE\Desktop\signolegis-backups",
    [switch]$Yes
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"
if (-not $From) {
    $newest = Get-ChildItem $Backups -Directory -Filter 'backup-*' -ErrorAction SilentlyContinue |
        Where-Object { Test-Path (Join-Path $_.FullName 'backup-complete.txt') } |
        Sort-Object Name -Descending | Select-Object -First 1
    if (-not $newest) { throw "There are no finished backups in $Backups" }
    $From = $newest.FullName
}
if (-not (Test-Path (Join-Path $From 'backup-complete.txt'))) { throw "That isn't a finished backup: $From" }
Assert-ServerStopped $Server
if (-not $Yes) {
    Write-Host "This replaces $Server"
    Write-Host "with the backup   $From"
    Write-Host "Everything that happened after that backup will be gone." -ForegroundColor Yellow
    if ((Read-Host "Type RESTORE to go ahead") -cne 'RESTORE') { Write-Host "Nothing was changed."; exit 1 }
}
# The server as it is now is saved first, so choosing the wrong backup can be undone.
& "$PSScriptRoot\backup.ps1" -Server $Server -Backups $Backups -Prefix 'before-restore' -Keep 3 -KeepDays 0
# Folder by folder, mirrored, so files added since the backup go away too. Folders the backup doesn't know are left alone.
foreach ($dir in Get-ChildItem $From -Directory) {
    robocopy $dir.FullName (Join-Path $Server $dir.Name) /MIR /R:1 /W:1 /NFL /NDL /NJH /NJS /NP /XF session.lock | Out-Null
    if ($LASTEXITCODE -ge 8) { throw "Restoring $($dir.Name) failed (robocopy code $LASTEXITCODE)." }
}
foreach ($file in Get-ChildItem $From -File | Where-Object Name -ne 'backup-complete.txt') {
    Copy-Item $file.FullName (Join-Path $Server $file.Name) -Force
}
Write-Host "Restored. Start the server with run.bat." -ForegroundColor Green
exit 0
