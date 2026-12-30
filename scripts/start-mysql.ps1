# Runs the local MySQL server in the foreground. Ctrl+C stops it.
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\load-env.ps1"
& "$env:MYSQL_HOME\bin\mysqld.exe" --no-defaults "--basedir=$env:MYSQL_HOME" "--datadir=$env:MYSQL_DATA" "--port=$env:MYSQL_PORT" --bind-address=127.0.0.1 --mysqlx=0 --console
