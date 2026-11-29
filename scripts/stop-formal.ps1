param()
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$record = Join-Path $root 'output\formal-runtime\processes.json'
if (-not (Test-Path $record)) { throw "No running app record at $record." }
$processes = Get-Content $record -Encoding UTF8 | ConvertFrom-Json
foreach ($entry in @($processes)) {
    $process = Get-Process -Id $entry.pid -ErrorAction SilentlyContinue
    if ($process) {
        Stop-Process -Id $entry.pid
        Write-Host "Stopped $($entry.pid) ($($entry.executable))"
    }
}
Remove-Item -LiteralPath $record -Force
Write-Host 'Formal app stopped. MySQL keeps running; stop it separately if needed.'
