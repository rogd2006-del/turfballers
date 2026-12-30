# One-time local setup: initialises a private MySQL data folder, creates the databases and
# writes random credentials to .env.local (ignored by Git). Safe to run again: it does nothing
# if .env.local already exists.
param(
    [string]$MySqlHome = "$env:USERPROFILE\tools\mysql-8.4.11-winx64",
    [string]$DataDir   = "$env:USERPROFILE\tools\mysql-data",
    [string]$AdminEmail = "admin@turfballers.local",
    [int]$Port = 3306
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$envFile = Join-Path $root '.env.local'
if (Test-Path $envFile) { Write-Host ".env.local already exists; nothing to do."; return }
if (-not (Test-Path "$MySqlHome\bin\mysqld.exe")) { throw "MySQL not found at $MySqlHome. Pass -MySqlHome." }

function New-Secret([int]$length) {
    $chars = 'abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789'
    $bytes = New-Object byte[] $length
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
    -join ($bytes | ForEach-Object { $chars[$_ % $chars.Length] })
}

$fresh = -not (Test-Path "$DataDir\mysql")
if (-not $fresh) { throw "$DataDir already holds a database but .env.local is missing. Restore it or move the folder." }
& "$MySqlHome\bin\mysqld.exe" --no-defaults --initialize-insecure "--basedir=$MySqlHome" "--datadir=$DataDir"
if ($LASTEXITCODE) { throw "MySQL initialisation failed" }

$rootPw = New-Secret 24; $dbPw = New-Secret 24
$server = Start-Process "$MySqlHome\bin\mysqld.exe" -PassThru -WindowStyle Hidden -ArgumentList @(
    '--no-defaults', "--basedir=`"$MySqlHome`"", "--datadir=`"$DataDir`"", "--port=$Port", '--bind-address=127.0.0.1', '--mysqlx=0')
try {
    $ready = $false
    foreach ($i in 1..60) {
        Start-Sleep 1
        & "$MySqlHome\bin\mysqladmin.exe" --no-defaults -h 127.0.0.1 -P $Port -u root ping 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
    }
    if (-not $ready) { throw "MySQL did not start" }

    $sql = @"
CREATE DATABASE turfballers CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE turfballers_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'turfballers'@'localhost' IDENTIFIED BY '$dbPw';
CREATE USER 'turfballers'@'127.0.0.1' IDENTIFIED BY '$dbPw';
GRANT ALL ON turfballers.* TO 'turfballers'@'localhost';
GRANT ALL ON turfballers.* TO 'turfballers'@'127.0.0.1';
GRANT ALL ON turfballers_test.* TO 'turfballers'@'localhost';
GRANT ALL ON turfballers_test.* TO 'turfballers'@'127.0.0.1';
ALTER USER 'root'@'localhost' IDENTIFIED BY '$rootPw';
"@
    $sql | & "$MySqlHome\bin\mysql.exe" --no-defaults -h 127.0.0.1 -P $Port -u root
    if ($LASTEXITCODE) { throw "Creating databases failed" }

    $lines = @(
        "MYSQL_HOME=$MySqlHome",
        "MYSQL_DATA=$DataDir",
        "MYSQL_PORT=$Port",
        "MYSQL_ROOT_PASSWORD=$rootPw",
        "DB_URL=jdbc:mysql://127.0.0.1:$Port/turfballers",
        "DB_USERNAME=turfballers",
        "DB_PASSWORD=$dbPw",
        "JWT_SECRET=$(New-Secret 48)",
        "ADMIN_EMAIL=$AdminEmail",
        "ADMIN_PASSWORD=$(New-Secret 16)"
    )
    [IO.File]::WriteAllLines($envFile, $lines)
    Write-Host "Done. Credentials are in $envFile"
} finally {
    # mysqld on Windows runs as a monitor plus a server process, so ask the server to shut down
    $env:MYSQL_PWD = if (Test-Path $envFile) { $rootPw } else { '' }
    & "$MySqlHome\bin\mysqladmin.exe" --no-defaults -h 127.0.0.1 -P $Port -u root shutdown
    $env:MYSQL_PWD = $null
    $server.WaitForExit(30000) | Out-Null
}
