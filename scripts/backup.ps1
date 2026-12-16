# Copies the server's worlds, plugins and settings into a new dated folder. Stop the server first.
#   .\scripts\backup.ps1
param(
    [string]$Server = "$env:USERPROFILE\Desktop\spigot server 26.3",
    [string]$Backups = "$env:USERPROFILE\Desktop\signolegis-backups",
    [int]$Keep = 5
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\common.ps1"
Assert-ServerStopped $Server

$dest = Join-Path $Backups ("backup-" + (Get-Date -Format 'yyyy-MM-dd_HH-mm-ss'))
New-Item -ItemType Directory -Force $dest | Out-Null
Write-Host "Backing up $Server"
Write-Host "        to $dest"
# Left out: things the server re-creates by itself.
robocopy $Server $dest /E /R:1 /W:1 /NFL /NDL /NJH /NJS /NP /XD (Join-Path $Server 'logs') (Join-Path $Server 'bundler') (Join-Path $Server 'libraries') (Join-Path $Server 'crash-reports') /XF session.lock | Out-Null
if ($LASTEXITCODE -ge 8) { throw "The copy failed (robocopy code $LASTEXITCODE). Don't trust this backup: $dest" }
Set-Content -Path (Join-Path $dest 'backup-complete.txt') -Value (Get-Date) -Encoding utf8

# Only finished backups count towards the ones we keep.
$old = Get-ChildItem $Backups -Directory -Filter 'backup-*' |
    Where-Object { Test-Path (Join-Path $_.FullName 'backup-complete.txt') } |
    Sort-Object Name -Descending | Select-Object -Skip $Keep
foreach ($b in $old) { Remove-Item -Recurse -Force $b.FullName -Confirm:$false }
Write-Host "Backup finished." -ForegroundColor Green
exit 0
