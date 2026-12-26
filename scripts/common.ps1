# Shared helpers for the local (non-Docker) scripts. Uses portable tools in .tools/ when present,
# otherwise whatever is on PATH (Java 21, Maven 3.9+, PostgreSQL 16+ with PostGIS, Node 20+).
$Root = Split-Path -Parent $PSScriptRoot
$Tools = Join-Path $Root '.tools'

function Use-PortableTools {
    $jdk = Get-ChildItem -Path $Tools -Directory -Filter 'jdk-21*' -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $env:JAVA_HOME = $jdk.FullName; $env:Path = "$($jdk.FullName)\bin;$env:Path" }
    $mvn = Join-Path $Tools 'maven\bin'
    if (Test-Path $mvn) { $env:Path = "$mvn;$env:Path" }
    $pg = Join-Path $Tools 'pgsql\bin'
    if (Test-Path $pg) { $env:Path = "$pg;$env:Path" }
    # Some Windows setups block Java's default temp dir for Unix-domain sockets used by NIO.
    $tmp = Join-Path $Tools 'tmp'
    New-Item -ItemType Directory -Force $tmp | Out-Null
    return ($tmp -replace '\\', '/')
}

# Windows PowerShell 5.1 splits "-Dname.with.dots=value" arguments on their way into mvn.cmd, so settings go
# through environment variables instead. JAVA_TOOL_OPTIONS reaches every JVM, including Surefire's forked test JVM.
function Set-MavenOpts([string]$Tmp) {
    $env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=$Tmp"
    $repo = Join-Path $Tools 'm2'
    if (Test-Path $repo) { $env:MAVEN_OPTS = "-Dmaven.repo.local=$($repo -replace '\\', '/')" }
}
