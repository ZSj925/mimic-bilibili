# Run after deployment. No credentials, writes, uploads, or video detail API calls.
[CmdletBinding()]
param([string]$BaseUrl = 'http://127.0.0.1:8180')

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Net.Http
$handler = New-Object System.Net.Http.HttpClientHandler
$handler.UseCookies = $false
$handler.AllowAutoRedirect = $false
$client = New-Object System.Net.Http.HttpClient($handler)
$client.BaseAddress = [Uri]$BaseUrl
$client.Timeout = [TimeSpan]::FromSeconds(15)

function Assert-Endpoint([string]$Path, [int]$Status, [string]$Type) {
    $response = $client.GetAsync($Path).GetAwaiter().GetResult()
    try {
        $actual = [int]$response.StatusCode
        $mime = $response.Content.Headers.ContentType.MediaType
        if ($actual -ne $Status -or ($Type -and $mime -ne $Type)) {
            throw "$Path returned $actual $mime, expected $Status $Type"
        }
        Write-Host "OK $actual $Path"
        return $response.Content.ReadAsStringAsync().GetAwaiter().GetResult()
    } finally { $response.Dispose() }
}

try {
    $html = Assert-Endpoint '/' 200 'text/html'
    $deepLink = Assert-Endpoint '/video/123' 200 'text/html'
    if ($html -ne $deepLink) { throw 'History fallback returned a different entry page.' }
    if ($html -notmatch 'src="(/assets/[^"]+\.js)"') { throw 'Cannot find Vite entry script.' }
    $null = Assert-Endpoint $Matches[1] 200 'application/javascript'
    $null = Assert-Endpoint '/assets/__missing__.js' 404 ''
    foreach ($path in '/api/auth/isLogin','/api/categories','/api/videos?size=1&sort=hot') {
        $result = Assert-Endpoint $path 200 'application/json' | ConvertFrom-Json
        if ($result.code -ne 0) { throw "Unexpected business code at $path" }
    }
    $private = Assert-Endpoint '/api/users/me' 401 'application/json' | ConvertFrom-Json
    if ($private.code -ne 40100) { throw 'Unexpected guest access result.' }
} finally { $client.Dispose() }
