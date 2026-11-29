param([switch]$SkipBuild, [switch]$NoBrowser)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$runtime = Join-Path $root 'output\formal-runtime'
New-Item -ItemType Directory -Force -Path $runtime | Out-Null

$envFile = Join-Path $root 'backend\.env.local'
if (-not (Test-Path $envFile)) {
    throw "Missing $envFile. Copy backend\.env.example to backend\.env.local and set DB_PASSWORD."
}
Get-Content $envFile -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
        $name = $matches[1]
        $value = $matches[2].Trim()
        if (-not (Test-Path "env:$name") -or -not (Get-Item "env:$name").Value) {
            Set-Item -Path "env:$name" -Value $value
        }
    }
}

& (Join-Path $PSScriptRoot 'start-local-db.ps1')

foreach ($port in @(8080, 5173)) {
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        if ($client.ConnectAsync('127.0.0.1', $port).Wait(300) -and $client.Connected) {
            throw "Port $port is already in use. Stop the existing app first."
        }
    } catch [System.AggregateException] { } finally { $client.Dispose() }
}

$java = if (Test-Path 'E:\JDK17\bin\java.exe') { 'E:\JDK17\bin\java.exe' } elseif ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java.exe' }
$mvn = (Get-Command mvn.cmd -ErrorAction Stop).Source
$node = (Get-Command node.exe -ErrorAction Stop).Source
$jar = Join-Path $root 'backend\target\holdem-0.1.0.jar'
$vite = Join-Path $root 'frontend\node_modules\vite\bin\vite.js'

if (-not $SkipBuild) {
    Push-Location (Join-Path $root 'backend')
    try {
        & $mvn -B -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw 'Backend build failed.' }
    } finally { Pop-Location }
}
if (-not (Test-Path $jar)) { throw 'Backend jar missing; run without -SkipBuild.' }
if (-not (Test-Path $vite)) { throw 'Frontend dependencies missing; run npm install in frontend.' }

$started = @()
try {
    $backend = Start-Process -FilePath $java -ArgumentList @('-Dfile.encoding=UTF-8', '-jar', "`"$jar`"", '--spring.profiles.active=formal') `
        -WorkingDirectory (Join-Path $root 'backend') -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $runtime 'backend.log') `
        -RedirectStandardError (Join-Path $runtime 'backend.err') -PassThru
    $started += $backend
    $frontend = Start-Process -FilePath $node -ArgumentList @("`"$vite`"") `
        -WorkingDirectory (Join-Path $root 'frontend') -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $runtime 'frontend.log') `
        -RedirectStandardError (Join-Path $runtime 'frontend.err') -PassThru
    $started += $frontend

    @($started | ForEach-Object {
        @{ pid = $_.Id; executable = $_.Path; startTimeUtc = $_.StartTime.ToUniversalTime().ToString('O') }
    }) | ConvertTo-Json | Set-Content -Encoding UTF8 (Join-Path $runtime 'processes.json')

    $ready = $false
    for ($attempt = 0; $attempt -lt 60; $attempt++) {
        if ($backend.HasExited -or $frontend.HasExited) { throw 'App process exited; see output/formal-runtime/*.err.' }
        try {
            $request = [System.Net.HttpWebRequest]::Create('http://127.0.0.1:5173/api/v1/health')
            $request.Proxy = $null
            $request.Timeout = 1000
            $response = $request.GetResponse()
            try {
                $reader = New-Object System.IO.StreamReader($response.GetResponseStream())
                try { $body = $reader.ReadToEnd() | ConvertFrom-Json } finally { $reader.Dispose() }
            } finally { $response.Dispose() }
            if ($body.data.status -eq 'UP') { $ready = $true; break }
        } catch { $healthError = $_.Exception.Message }
        Start-Sleep -Milliseconds 500
    }
    if (-not $ready) { throw "App health check timed out: $healthError" }

    Write-Host 'Formal app ready: http://127.0.0.1:5173'
    Write-Host 'LAN clients: use this machine IP on port 5173; set HOLDEM_ALLOWED_ORIGINS (see docs/16).'
    if (-not $NoBrowser) { Start-Process 'http://127.0.0.1:5173' }
} catch {
    foreach ($process in $started) { if (-not $process.HasExited) { Stop-Process -Id $process.Id } }
    throw
}
