param([int]$RosterPort = 18080)
$ErrorActionPreference = 'Stop'
$labRoot = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
Set-Location -LiteralPath $labRoot
$env:JAVA_TOOL_OPTIONS = '-Duser.timezone=UTC'
$env:VTH_ENVIRONMENT = 'dev'
$env:ROSTER_SERVICE_URL = "http://localhost:$RosterPort"
$env:ANALYTICS_SERVICE_URL = 'http://localhost:8081'
New-Item -ItemType Directory -Path '.runtime/logs' -Force | Out-Null
docker compose -p kozynets-lab01 -f docker-compose.yml -f compose.local.yml up -d --wait
if ($LASTEXITCODE -ne 0) { throw 'PostgreSQL startup failed' }
& ./gradlew.bat installDist --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Service build failed' }
$javaExe = (Get-Command java).Source
foreach ($entry in @(
    @('roster-service', 'roster', '15432', 'roster_db', "$RosterPort"),
    @('match-analytics-service', 'analytics', '15433', 'analytics_db', '8081'),
    @('rank-calculator-service', 'rank', '', '', '8082')
)) {
    $serviceName = $entry[0]
    $env:PORT = $entry[4]
    if ($entry[2]) {
        $env:JDBC_DATABASE_URL = "jdbc:postgresql://127.0.0.1:$($entry[2])/$($entry[3])"
    } else {
        Remove-Item Env:JDBC_DATABASE_URL -ErrorAction SilentlyContinue
    }
    $classpath = Join-Path $labRoot "$serviceName/build/install/$serviceName/lib/*"
    $startOptions = @{
        FilePath = $javaExe
        ArgumentList = @('-Xmx192m', '-cp', ('"' + $classpath + '"'),
            "ua.cdu.edu.fotius.fspm.valorant.$($entry[1]).Application")
        WorkingDirectory = $labRoot
        WindowStyle = 'Hidden'
        PassThru = $true
        RedirectStandardOutput = Join-Path $labRoot ".runtime/logs/$serviceName.log"
        RedirectStandardError = Join-Path $labRoot ".runtime/logs/$serviceName.err.log"
    }
    $process = Start-Process @startOptions
    Write-Output "$serviceName :$env:PORT PID=$($process.Id)"
}
@"
VITE_ROSTER_SERVICE_URL=http://localhost:$RosterPort
VITE_ANALYTICS_SERVICE_URL=http://localhost:8081
VITE_MODE_NAME=Local Fullstack
"@ | Set-Content -LiteralPath 'frontend/.env.development.local' -Encoding utf8
Remove-Item Env:PORT, Env:JDBC_DATABASE_URL -ErrorAction SilentlyContinue
npm.cmd --prefix frontend install
if ($LASTEXITCODE -ne 0) { throw 'Frontend dependency installation failed' }
npm.cmd --prefix frontend run dev
