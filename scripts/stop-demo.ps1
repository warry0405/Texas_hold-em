param()
Write-Warning 'stop-demo.ps1 is deprecated: delegating to stop-formal.ps1.'
& (Join-Path $PSScriptRoot 'stop-formal.ps1')
