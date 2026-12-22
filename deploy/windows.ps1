[CmdletBinding()]
param(
    [string]$NginxHome = $env:BILIBILI_NGINX_HOME,
    [ValidateSet('Validate', 'Deploy', 'Stop', 'StartProject', 'StopProject')][string]$Action = 'Deploy'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

$project = Split-Path -Parent $PSScriptRoot
if (-not $NginxHome) {
    $installs = @(Get-ChildItem -Path "$PSScriptRoot\.local\nginx*\nginx.exe" -File -ErrorAction SilentlyContinue)
    if ($installs.Count -ne 1) {
        throw 'Extract one Nginx distribution under deploy\.local or set BILIBILI_NGINX_HOME to its full path.'
    }
    $NginxHome = $installs[0].DirectoryName
}

$root = ([System.IO.Path]::GetFullPath($NginxHome) -replace '[\\/]+$', '')
if ($NginxHome -notmatch '^(?:[A-Za-z]:[\\/]|[\\/]{2}[^\\/]+[\\/][^\\/]+)' -or $root -match '^[A-Za-z]:$') {
    throw 'NginxHome must be an absolute non-root path.'
}
if (-not (Test-Path -LiteralPath $root -PathType Container)) { throw "NginxHome not found: $root" }
$exe = Join-Path $root 'nginx.exe'
if (-not (Test-Path -LiteralPath $exe -PathType Leaf)) { throw "nginx.exe not found: $exe" }

$prefix = ($root -replace '\\', '/') + '/'
$configRel = 'conf/windows.conf'
$confSrc = Join-Path $PSScriptRoot 'nginx\windows.conf'
$distSrc = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..\bilibili-ui\dist'))
$confDir = Join-Path $root 'conf'
$confDst = Join-Path $confDir 'windows.conf'
$logsDir = Join-Path $root 'logs'
$pidFile = Join-Path $logsDir 'bilibili.pid'
$webRoot = Join-Path $root 'html\bilibili'

function Invoke-Nginx {
    param([Parameter(Mandatory = $true)][string]$Mode)
    if ($Mode -eq 'test') {
        & $exe -p $prefix -c $configRel -t
    } else {
        & $exe -p $prefix -c $configRel -s $Mode
    }
    if ($LASTEXITCODE -ne 0) { throw ("nginx {0} failed with exit code {1}." -f $Mode, $LASTEXITCODE) }
}

function Get-ManagedProcess {
    if (-not (Test-Path -LiteralPath $pidFile -PathType Leaf)) { return $null }
    $line = Get-Content -LiteralPath $pidFile -TotalCount 1
    $procId = 0
    if ($null -eq $line -or -not [int]::TryParse($line.Trim(), [ref]$procId)) { throw "Invalid nginx pid file: $pidFile" }
    $proc = Get-Process -Id $procId -ErrorAction SilentlyContinue
    if ($null -eq $proc) { return $null }
    $sameExe = $false
    try { $sameExe = [string]::Equals($proc.Path, $exe, [System.StringComparison]::OrdinalIgnoreCase) } catch { $sameExe = $false }
    if (-not $sameExe) { throw "PID file $pidFile points to another process; refusing to touch it." }
    return $proc
}

# The quoted absolute project path distinguishes this JVM from IDE sessions and other checkouts.
$javaTag = '"-Dmimic.bilibili.root=' + $project + '"'
function Get-ProjectJava {
    $matchesProject = @(Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" |
        Where-Object { $_.CommandLine -and $_.CommandLine.Contains($javaTag) })
    if ($matchesProject.Count -gt 1) { throw 'Multiple project JVMs detected. Check running processes.' }
    if ($matchesProject.Count -eq 1) {
        return Get-Process -Id $matchesProject[0].ProcessId -ErrorAction SilentlyContinue
    }
}

function Test-ListeningPort([int]$Port) {
    $listeners = [Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners()
    return $listeners.Port -contains $Port
}

function Wait-ForService([string]$Url, [int]$Seconds, $Process = $null) {
    $deadline = [DateTime]::UtcNow.AddSeconds($Seconds)
    do {
        if ($Process -and $Process.HasExited) { throw 'Backend exited. See logs\bilibili-web.log.' }
        try {
            $result = Invoke-RestMethod -Uri $Url -TimeoutSec 2 -UseBasicParsing
            if ($result.code -eq 0) { return }
        } catch {
            # A new process can take several seconds to start listening.
        }
        Start-Sleep -Milliseconds 500
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "Not ready: $Url. Check the backend and Nginx logs."
}

function Start-Project {
    $nginx = Get-ManagedProcess
    if (-not $nginx -and (Test-ListeningPort 8180)) { throw 'Port 8180 is occupied by another application.' }
    $backend = Get-ProjectJava
    $external = -not $backend -and (Test-ListeningPort 8080)
    if ($external) {
        # Reuse a compatible backend started separately. Never stop it from stop.bat.
        Wait-ForService 'http://127.0.0.1:8080/auth/isLogin' 3
        Write-Host 'Using the existing backend on port 8080.'
    }
    $ui = Join-Path $project 'bilibili-ui'
    if (-not (Test-Path -LiteralPath "$distSrc\index.html")) {
        & pnpm.cmd --dir $ui install --frozen-lockfile
        if ($LASTEXITCODE -ne 0) { throw 'Frontend dependency installation failed.' }
        & pnpm.cmd --dir $ui build
        if ($LASTEXITCODE -ne 0) { throw 'Frontend build failed.' }
    }
    $started = $false
    try {
        if (-not $backend -and -not $external) {
            $jarPattern = "$project\bilibili-web\target\bilibili-web-*.jar"
            if (-not (Test-Path $jarPattern)) {
                & "$project\mvnw.cmd" -f "$project\pom.xml" -DskipTests package
                if ($LASTEXITCODE -ne 0) { throw 'Backend build failed.' }
            }
            $jar = Get-ChildItem $jarPattern -File | Sort-Object LastWriteTime -Descending | Select-Object -First 1
            if (-not $jar) { throw 'Missing bilibili-web JAR.' }
            # Use a real local directory for Windows JDK loopback sockets.
            $tmp = New-Item -ItemType Directory -Path "$PSScriptRoot\.local\tmp" -Force
            $javaArgs = @($javaTag, ('"-Djdk.net.unixdomain.tmpdir=' + $tmp.FullName + '"'),
                '-jar', ('"' + $jar.FullName + '"'), '--server.address=127.0.0.1', '--server.port=8080')
            $backend = Start-Process -FilePath java.exe -ArgumentList $javaArgs -WorkingDirectory $project -WindowStyle Hidden -PassThru
            $started = $true
            Write-Host "Starting Spring Boot (PID $($backend.Id))..."
        }
        if (-not $external) { Wait-ForService 'http://127.0.0.1:8080/auth/isLogin' 60 $backend }
        & $PSCommandPath -NginxHome $root -Action Deploy
        Wait-ForService 'http://127.0.0.1:8180/api/auth/isLogin' 15
        & "$PSScriptRoot\smoke.ps1"
    } catch {
        if (-not $nginx -and (Get-ManagedProcess)) { Invoke-Nginx -Mode 'quit' }
        if ($started -and -not $backend.HasExited) { $backend.Kill() }
        throw
    }
}

if ($Action -in 'StartProject', 'StopProject') {
    # Serialize double clicks, including a stop requested during startup.
    $runtime = New-Item -ItemType Directory -Path "$PSScriptRoot\.local" -Force
    try {
        $lock = [IO.File]::Open((Join-Path $runtime.FullName 'project.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
    } catch [IO.IOException] {
        throw 'Another start/stop operation is in progress. Please retry shortly.'
    }
    try {
        if ($Action -eq 'StartProject') {
            Start-Project
        } else {
            & $PSCommandPath -NginxHome $root -Action Stop
            $backend = Get-ProjectJava
            if ($backend) {
                $backend.Kill()
                if (-not $backend.WaitForExit(10000)) { throw 'Backend did not stop.' }
                Write-Host 'Spring Boot stopped.'
            }
        }
    } finally {
        $lock.Dispose()
    }
    return
}

if ($Action -eq 'Stop') {
    $proc = Get-ManagedProcess
    if ($proc) {
        Invoke-Nginx -Mode 'quit'
        if (-not $proc.WaitForExit(15000)) { throw 'Nginx is still draining connections. Retry later.' }
        Write-Host 'Nginx stopped.'
    }
    return
}

if ($Action -eq 'Validate') {
    Invoke-Nginx -Mode 'test'
    Write-Host 'Nginx configuration is valid.'
    exit 0
}

if (-not (Test-Path -LiteralPath $confSrc -PathType Leaf)) { throw "Source config not found: $confSrc" }
if (-not (Test-Path -LiteralPath $distSrc -PathType Container)) { throw "Frontend dist directory not found: $distSrc" }
$proc = Get-ManagedProcess

New-Item -ItemType Directory -Path $confDir -Force | Out-Null
New-Item -ItemType Directory -Path $logsDir -Force | Out-Null
New-Item -ItemType Directory -Path $webRoot -Force | Out-Null
Copy-Item -LiteralPath $confSrc -Destination $confDst -Force
Get-ChildItem -LiteralPath $distSrc -Force | Copy-Item -Destination $webRoot -Recurse -Force
Invoke-Nginx -Mode 'test'

if ($null -ne $proc) {
    Invoke-Nginx -Mode 'reload'
    Write-Host ("Deployed and reloaded nginx pid {0}." -f $proc.Id)
} else {
    $quotedPrefix = '"' + $prefix + '"'
    Start-Process -FilePath $exe -ArgumentList @('-p', $quotedPrefix, '-c', $configRel) -WorkingDirectory $root -WindowStyle Hidden | Out-Null
    Write-Host 'Deployed and started nginx.'
}
