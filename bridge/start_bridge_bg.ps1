param(
    [int]$Port = 8787,
    [int]$DiscoveryPort = 8788,
    [string]$Workspace = (Resolve-Path "$PSScriptRoot\..").Path
)

$ErrorActionPreference = "SilentlyContinue"
$logDir = Join-Path $PSScriptRoot "data"
if (-not (Test-Path $logDir)) { New-Item -ItemType Directory -Path $logDir -Force | Out-Null }
$logFile = Join-Path $logDir "bridge.log"
$errFile = Join-Path $logDir "bridge.err.log"
$pidFile = Join-Path $logDir "bridge.pid"

# Stop any previous Antigravity bridge server.py process listening on the same port
$existing = Get-CimInstance Win32_Process | Where-Object {
    $_.CommandLine -match "BFAi Lab\\bridge\\server\.py"
}
foreach ($proc in $existing) {
    Stop-Process -Id $proc.ProcessId -Force -ErrorAction SilentlyContinue
}
Start-Sleep -Milliseconds 300

$pythonw = "C:\Users\Admin\AppData\Local\Programs\Python\Python312\pythonw.exe"
if (-not (Test-Path $pythonw)) {
    $pythonw = (Get-Command pythonw -ErrorAction SilentlyContinue).Source
}
if (-not $pythonw) {
    $pythonw = (Get-Command python).Source
}

$serverPy = Join-Path $PSScriptRoot "server.py"
$argList = @(
    "`"$serverPy`"",
    "--port", "$Port",
    "--discovery-port", "$DiscoveryPort",
    "--workspace", "`"$Workspace`""
)

$started = Start-Process -FilePath $pythonw -ArgumentList $argList -WorkingDirectory $PSScriptRoot -WindowStyle Hidden -RedirectStandardOutput $logFile -RedirectStandardError $errFile -PassThru
Set-Content -Path $pidFile -Value $started.Id -Encoding ASCII
Write-Output "Started Antigravity Companion Bridge PID=$($started.Id) on port $Port (UDP discovery $DiscoveryPort)"
