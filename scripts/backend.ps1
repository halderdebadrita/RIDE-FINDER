<#
.SYNOPSIS
  Run, test or package the Spring Boot backend locally (profile "local", http://localhost:8080).
.EXAMPLE
  ./scripts/backend.ps1          # run
  ./scripts/backend.ps1 test     # unit + integration tests (needs ridefinder_test DB or Docker)
  ./scripts/backend.ps1 package
#>
param([ValidateSet('run', 'test', 'package')][string]$Action = 'run')
. "$PSScriptRoot/common.ps1"
$tmp = Use-PortableTools
Set-MavenOpts $tmp
Push-Location (Join-Path $Root 'backend')
try {
    switch ($Action) {
        'run' {
            mvn -B -DskipTests package
            if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
            $jar = Get-ChildItem target -Filter 'ride-finder-backend-*.jar' | Where-Object { $_.Name -notlike '*.original' } | Select-Object -First 1
            java "-Djdk.net.unixdomain.tmpdir=$tmp" -jar $jar.FullName
        }
        'test' { mvn -B test }
        'package' { mvn -B -DskipTests package }
    }
} finally { Pop-Location }
exit $LASTEXITCODE
