param([switch]$SkipBuild, [switch]$NoBrowser)
Write-Warning 'start-demo.ps1 is deprecated: the browser UI now runs against the formal profile. Delegating to start-formal.ps1.'
& (Join-Path $PSScriptRoot 'start-formal.ps1') -SkipBuild:$SkipBuild -NoBrowser:$NoBrowser
