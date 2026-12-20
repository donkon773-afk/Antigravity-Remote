param(
    [int]$Port = 8787,
    [string]$Workspace = (Resolve-Path "$PSScriptRoot\..").Path,
    [string]$Token = $env:AGY_BRIDGE_TOKEN
)

Write-Host "Starting Antigravity Companion Bridge on port $Port..." -ForegroundColor Cyan
$argsList = @("$PSScriptRoot\server.py", "--port", "$Port", "--workspace", "$Workspace")
if ($Token) {
    $argsList += @("--token", "$Token")
}
python @argsList
