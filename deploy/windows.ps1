[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidateNotNullOrEmpty()][string]$NginxHome,
    [ValidateSet('Validate', 'Deploy', 'Stop')][string]$Action = 'Deploy'
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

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

if ($Action -eq 'Stop') {
    $proc = Get-ManagedProcess
    if ($null -eq $proc) { Write-Host 'Managed nginx instance is not running.'; exit 0 }
    Invoke-Nginx -Mode 'quit'
    Write-Host ("Graceful stop requested for nginx pid {0}." -f $proc.Id)
    exit 0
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
