param([string]$MySqlHome = 'C:\Program Files\MySQL\MySQL Server 9.2')
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$data = Join-Path $root '.mysql\data'
$mysqld = Join-Path $MySqlHome 'bin\mysqld.exe'
if (-not (Test-Path $mysqld)) { throw "mysqld not found: $mysqld" }
if (-not (Test-Path (Join-Path $data 'mysql'))) { throw "Database not initialized at $data. Run the documented initialize step first." }

$probe = New-Object System.Net.Sockets.TcpClient
try {
    if ($probe.ConnectAsync('127.0.0.1', 3306).Wait(300) -and $probe.Connected) {
        Write-Host 'MySQL already listening on 127.0.0.1:3306.'
        exit 0
    }
} catch [System.AggregateException] { } finally { $probe.Dispose() }

$errorLog = Join-Path $root '.mysql\mysqld.err'
$arguments = @(
    "--basedir=`"$MySqlHome`"",
    "--datadir=`"$data`"",
    '--port=3306',
    '--bind-address=127.0.0.1',
    '--mysqlx=OFF',
    '--character-set-server=utf8mb4',
    '--collation-server=utf8mb4_0900_ai_ci',
    "--log-error=`"$errorLog`""
) -join ' '
$process = Start-Process -FilePath $mysqld -ArgumentList $arguments -WindowStyle Hidden -PassThru
for ($attempt = 0; $attempt -lt 30; $attempt++) {
    Start-Sleep -Milliseconds 500
    $client = New-Object System.Net.Sockets.TcpClient
    try {
        if ($client.ConnectAsync('127.0.0.1', 3306).Wait(300) -and $client.Connected) {
            Write-Host "MySQL ready on 127.0.0.1:3306 (pid $($process.Id))."
            exit 0
        }
    } catch [System.AggregateException] { } finally { $client.Dispose() }
}
throw "MySQL did not start; see $errorLog"
