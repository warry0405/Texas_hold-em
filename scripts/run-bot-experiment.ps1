param(
    [int]$Deals = 500
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$java = if (Test-Path 'E:\JDK17\bin\java.exe') { 'E:\JDK17\bin\java.exe' } elseif ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java.exe' }
$mvn = (Get-Command mvn.cmd -ErrorAction Stop).Source

Push-Location (Join-Path $root 'backend')
try {
    & $mvn -B -q -DskipTests compile
    if ($LASTEXITCODE -ne 0) { throw 'Backend compile failed.' }
} finally { Pop-Location }

Push-Location $root
try {
    & $java -cp 'backend\target\classes' com.course.holdem.experiment.BotExperiment $Deals
    if ($LASTEXITCODE -ne 0) { throw 'Experiment failed.' }
} finally { Pop-Location }

Write-Host "Results written to output/experiment/."
