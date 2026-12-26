<#
.SYNOPSIS
  Start, stop or initialise a local PostgreSQL + PostGIS cluster on port 5433 (no Docker).
.EXAMPLE
  ./scripts/db.ps1 init     # first time: creates cluster, role and databases
  ./scripts/db.ps1 start
  ./scripts/db.ps1 stop
#>
param([ValidateSet('init', 'start', 'stop', 'status')][string]$Action = 'start')
. "$PSScriptRoot/common.ps1"
Use-PortableTools | Out-Null
$data = Join-Path $Tools 'pgdata'
$log = Join-Path $data 'server.log'

switch ($Action) {
    'init' {
        if (Test-Path $data) { Write-Host "Cluster already exists at $data"; break }
        initdb -D $data -U postgres -A scram-sha-256 --pwprompt -E UTF8
        pg_ctl -D $data -o '-p 5433' -l $log start -w
        Write-Host 'Creating role and databases (you will be asked for the postgres password)...'
        psql -h localhost -p 5433 -U postgres -c "CREATE ROLE ridefinder LOGIN PASSWORD 'ridefinder';"
        foreach ($db in 'ridefinder', 'ridefinder_test') {
            psql -h localhost -p 5433 -U postgres -c "CREATE DATABASE $db OWNER ridefinder;"
            psql -h localhost -p 5433 -U postgres -d $db -c 'CREATE EXTENSION IF NOT EXISTS postgis; CREATE EXTENSION IF NOT EXISTS pgcrypto;'
        }
    }
    'start' { pg_ctl -D $data -o '-p 5433' -l $log start -w }
    'stop' { pg_ctl -D $data stop -m fast }
    'status' { pg_ctl -D $data status }
}
