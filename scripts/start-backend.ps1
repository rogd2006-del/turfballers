# Runs the backend on port 8080 using .env.local. MySQL must already be running.
param([switch]$Test)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\load-env.ps1"
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User') }
$mvn = (Get-Command mvn.cmd -ErrorAction SilentlyContinue).Source
if (-not $mvn) { $mvn = "$env:USERPROFILE\tools\apache-maven-3.9.16\bin\mvn.cmd" }
Set-Location (Join-Path (Split-Path $PSScriptRoot -Parent) 'backend')
if ($Test) {
    # Tests wipe their database, so they use a separate one
    $env:TEST_DB_URL = "jdbc:mysql://127.0.0.1:$env:MYSQL_PORT/turfballers_test"
    & $mvn -B -ntp clean package
} else {
    & $mvn -B -ntp spring-boot:run
}
exit $LASTEXITCODE
