<#
.SYNOPSIS
  Install, run, test or build the React frontend (http://localhost:5173, proxies /api and /ws to :8080).
.EXAMPLE
  ./scripts/frontend.ps1          # install if needed, then dev server
  ./scripts/frontend.ps1 test
  ./scripts/frontend.ps1 build
#>
param([ValidateSet('dev', 'test', 'build')][string]$Action = 'dev')
. "$PSScriptRoot/common.ps1"
Push-Location (Join-Path $Root 'frontend')
try {
    if (-not (Test-Path node_modules)) {
        npm ci --no-audit --no-fund
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    switch ($Action) {
        'dev' { npm run dev }
        'test' { npm run typecheck; if ($LASTEXITCODE -eq 0) { npm test } }
        'build' { npm run build }
    }
} finally { Pop-Location }
exit $LASTEXITCODE
