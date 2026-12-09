<#
.SYNOPSIS
    Integrated one-command setup for SlotMind: Spring Boot backend + Vite frontend.

.DESCRIPTION
    Starts both halves of the app from a single command, in the right order:

      1. picks a free backend port (8080 when free, otherwise the first free port in 8081..8090 -
         on this machine Apache httpd owns 8080, see README "Port note");
      2. installs frontend dependencies with `npm.cmd install` when `frontend/node_modules` is missing;
      3. boots the backend with `mvn spring-boot:run --server.port=<port>` and waits until
         `GET /providers` answers 200 (up to 180s), so Vite never proxies to a dead socket;
      4. starts `npm.cmd run dev` in the foreground with VITE_BACKEND_URL pointing at that port
         (frontend/vite.config.ts reads it), then stops the backend when Vite exits.

    Backend output is written to `.logs/backend.out.log` and `.logs/backend.err.log`.

.PARAMETER BackendPort
    Pin the backend port. Default 0 = auto-select (8080, then 8081..8090). Fails fast if pinned
    and already in use.

.PARAMETER FrontendPort
    Vite dev-server port. Default 5173 (the origin already allowed by the backend's CORS config).

.PARAMETER SkipInstall
    Never run `npm.cmd install`, even when `frontend/node_modules` is missing.

.PARAMETER Stop
    Kill a backend started by a previous run (recorded in `.logs/backend.pid`) and exit.

.EXAMPLE
    .\start.ps1
    Backend on the first free port, frontend on http://localhost:5173.

.EXAMPLE
    .\start.ps1 -BackendPort 8081 -FrontendPort 5173
    Both ports pinned.

.EXAMPLE
    .\start.ps1 -Stop
    Stop an orphaned backend left behind after Ctrl+C.

.NOTES
    AC-FND-05: CORS allows http://localhost:5173 and http://localhost:4200 only, so keep the
    frontend port at 5173 unless the CORS config changes too.
#>
[CmdletBinding()]
param(
    [int]$BackendPort = 0,
    [int]$FrontendPort = 5173,
    [switch]$SkipInstall,
    [switch]$Stop
)

$ErrorActionPreference = 'Stop'

$root = $PSScriptRoot
$backendDir = Join-Path $root 'backend'
$frontendDir = Join-Path $root 'frontend'
$logDir = Join-Path $root '.logs'
$backendPidFile = Join-Path $logDir 'backend.pid'

function Test-PortFree {
    param([Parameter(Mandatory = $true)][int]$Port)

    try {
        $listening = Get-NetTCPConnection -State Listen -LocalPort $Port -ErrorAction SilentlyContinue
        return ($null -eq $listening)
    }
    catch {
        # Get-NetTCPConnection is unavailable on some hosts; fall back to a connect probe.
        $client = New-Object System.Net.Sockets.TcpClient
        try {
            $client.Connect('127.0.0.1', $Port)
            return $false
        }
        catch {
            return $true
        }
        finally {
            $client.Dispose()
        }
    }
}

function Resolve-BackendPort {
    param([int]$Requested)

    if ($Requested -gt 0) {
        if (-not (Test-PortFree -Port $Requested)) {
            throw "Port $Requested is already in use. Pick another port with -BackendPort (or free it) and run again."
        }
        return $Requested
    }

    if (Test-PortFree -Port 8080) { return 8080 }

    foreach ($candidate in 8081..8090) {
        if (Test-PortFree -Port $candidate) { return $candidate }
    }

    throw 'No free backend port found in 8080..8090. Free one or pass -BackendPort <port>.'
}

function Stop-BackendFromPidFile {
    if (-not (Test-Path -LiteralPath $backendPidFile)) { return }

    $rawPid = Get-Content -LiteralPath $backendPidFile -ErrorAction SilentlyContinue | Select-Object -First 1
    $savedPid = 0
    if ($rawPid) { [void][int]::TryParse(([string]$rawPid).Trim(), [ref]$savedPid) }

    try {
        if ($savedPid -gt 0 -and (Get-Process -Id $savedPid -ErrorAction SilentlyContinue)) {
            Write-Host "Stopping backend (PID $savedPid) ..." -ForegroundColor DarkYellow
            # /T kills the mvn.cmd child tree, otherwise the forked Spring Boot JVM keeps the port.
            $previousPreference = $ErrorActionPreference
            $ErrorActionPreference = 'Continue'
            try {
                # A process that died a moment ago makes taskkill write to stderr; that is not a failure.
                & taskkill.exe /PID $savedPid /T /F 2>&1 | Out-Null
            }
            finally {
                $ErrorActionPreference = $previousPreference
            }
        }
    }
    finally {
        # Always drop the pid file, even for a stale PID: the next run must not chase a dead process.
        Remove-Item -LiteralPath $backendPidFile -ErrorAction SilentlyContinue
    }
}

if ($Stop) {
    Stop-BackendFromPidFile
    Write-Host 'SlotMind backend stopped.' -ForegroundColor Green
    return
}

# --- preconditions -----------------------------------------------------------------------------
foreach ($tool in @('mvn.cmd', 'npm.cmd')) {
    if (-not (Get-Command $tool -ErrorAction SilentlyContinue)) {
        throw "$tool was not found on PATH. Install it (Maven 3.9+ / Node 20+) and run this script again."
    }
}

if (-not (Test-Path -LiteralPath (Join-Path $backendDir 'pom.xml'))) {
    throw "backend/pom.xml not found next to start.ps1 (looked in $backendDir)."
}

if (-not (Test-Path -LiteralPath (Join-Path $frontendDir 'package.json'))) {
    throw "frontend/package.json not found next to start.ps1 (looked in $frontendDir)."
}

$backendPort = Resolve-BackendPort -Requested $BackendPort
New-Item -ItemType Directory -Force -Path $logDir | Out-Null

# A previous run that was interrupted must not keep holding the port this run needs.
Stop-BackendFromPidFile

if (-not $SkipInstall -and -not (Test-Path -LiteralPath (Join-Path $frontendDir 'node_modules'))) {
    Write-Host 'Installing frontend dependencies (npm.cmd install) ...' -ForegroundColor Cyan
    Push-Location $frontendDir
    try {
        & npm.cmd install --no-fund --no-audit
        if ($LASTEXITCODE -ne 0) { throw "npm.cmd install failed with exit code $LASTEXITCODE." }
    }
    finally {
        Pop-Location
    }
}

# --- backend -----------------------------------------------------------------------------------
$backendOutLog = Join-Path $logDir 'backend.out.log'
$backendErrLog = Join-Path $logDir 'backend.err.log'

Write-Host "Starting backend on http://localhost:$backendPort (log: $backendOutLog)" -ForegroundColor Cyan
$backendProcess = Start-Process -FilePath 'mvn.cmd' `
    -ArgumentList @('spring-boot:run', "-Dspring-boot.run.arguments=--server.port=$backendPort") `
    -WorkingDirectory $backendDir `
    -RedirectStandardOutput $backendOutLog `
    -RedirectStandardError $backendErrLog `
    -WindowStyle Hidden `
    -PassThru

Set-Content -LiteralPath $backendPidFile -Value $backendProcess.Id

try {
    $healthUrl = "http://localhost:$backendPort/providers"
    $deadline = (Get-Date).AddSeconds(180)
    Write-Host "Waiting for the backend ($healthUrl) ..." -ForegroundColor Cyan

    $ready = $false
    while ((Get-Date) -lt $deadline) {
        if ($backendProcess.HasExited) {
            throw "Backend exited with code $($backendProcess.ExitCode). See $backendOutLog and $backendErrLog."
        }

        try {
            $response = Invoke-WebRequest -Uri $healthUrl -UseBasicParsing -TimeoutSec 5
            if ($response.StatusCode -eq 200) { $ready = $true; break }
        }
        catch {
            Start-Sleep -Milliseconds 1500
        }
    }

    if (-not $ready) {
        throw "Backend did not answer $healthUrl within 180 seconds. See $backendOutLog."
    }

    # --- frontend -------------------------------------------------------------------------------
    # frontend/vite.config.ts proxies /appointments, /providers, /slots, /suggestions to this URL.
    $env:VITE_BACKEND_URL = "http://localhost:$backendPort"
    $frontendUrl = "http://localhost:$FrontendPort"

    Write-Host ''
    Write-Host 'SlotMind is up:' -ForegroundColor Green
    Write-Host "  frontend  $frontendUrl" -ForegroundColor Green
    Write-Host "  backend   http://localhost:$backendPort" -ForegroundColor Green
    Write-Host "  h2        http://localhost:$backendPort/h2-console" -ForegroundColor Green
    Write-Host '  Ctrl+C stops Vite; the backend is stopped on exit (or run .\start.ps1 -Stop).' -ForegroundColor DarkGray
    Write-Host ''

    Push-Location $frontendDir
    try {
        & npm.cmd run dev -- --port $FrontendPort --strictPort
        if ($LASTEXITCODE -ne 0) { throw "Vite dev server exited with code $LASTEXITCODE." }
    }
    finally {
        Pop-Location
    }
}
catch {
    Write-Host ''
    Write-Host "ERROR: $($_.Exception.Message)" -ForegroundColor Red
    Write-Host 'The backend was stopped. Fix the cause above and run .\start.ps1 again.' -ForegroundColor Yellow
    Write-Host ''
    exit 1
}
finally {
    Stop-BackendFromPidFile
}
