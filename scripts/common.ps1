# Shared by the other scripts.
function Assert-ServerStopped([string]$Server) {
    if (-not (Test-Path $Server)) { throw "Can't find the server folder: $Server" }
    # A running server holds its worlds' session.lock files.
    foreach ($lock in Get-ChildItem $Server -Directory | ForEach-Object { Join-Path $_.FullName 'session.lock' } | Where-Object { Test-Path $_ }) {
        $f = $null
        try {
            $f = [IO.File]::Open($lock, 'Open', 'Read', 'None')
            $null = $f.ReadByte()
        } catch {
            throw "The server looks like it's running. Type 'stop' in the server window, wait for it to close, then try again."
        } finally {
            if ($f) { $f.Close() }
        }
    }
}
