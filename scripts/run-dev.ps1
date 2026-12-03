# Jalankan backend lokal + ngrok (domain tetap) + install APK ke HP.
# Pemakaian:  .\scripts\run-dev.ps1
#             .\scripts\run-dev.ps1 -SkipInstall   # hanya backend + ngrok

param(
    [switch]$SkipInstall
)

$ErrorActionPreference = 'Stop'

# --- Konfigurasi tetap proyek SiRPS ---
$NgrokDomain     = 'direction-stylishly-jubilant.ngrok-free.dev'
$DefaultPort     = 5001   # harus sama dengan PORT di backend/backend/.env
$BackendDir      = Join-Path $PSScriptRoot '..\backend\backend'
$FrontendDir     = Join-Path $PSScriptRoot '..\frontend'
$ApiBaseUrl      = "https://$NgrokDomain"

function Get-BackendPort {
    $envFile = Join-Path $BackendDir '.env'
    if (Test-Path $envFile) {
        $line = Select-String -Path $envFile -Pattern '^\s*PORT\s*=\s*(\d+)' | Select-Object -First 1
        if ($line) { return [int]$line.Matches[0].Groups[1].Value }
    }
    return $DefaultPort
}

$Port = Get-BackendPort
Write-Host "== SiRPS dev runner ==" -ForegroundColor Cyan
Write-Host "Port backend : $Port"
Write-Host "Domain ngrok : $NgrokDomain"
if ($Port -ne $DefaultPort) {
    Write-Warning "PORT di .env ($Port) berbeda dari default proyek ($DefaultPort). Tunnel akan tetap mengikuti nilai .env."
}

# 1. Backend
$listening = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if ($listening) {
    Write-Host "[1/3] Backend sudah berjalan di port $Port." -ForegroundColor Green
} else {
    Write-Host "[1/3] Menjalankan backend..." -ForegroundColor Yellow
    Start-Process -FilePath 'npm.cmd' -ArgumentList 'run', 'dev' -WorkingDirectory $BackendDir -WindowStyle Minimized
    $deadline = (Get-Date).AddSeconds(60)
    while ((Get-Date) -lt $deadline) {
        if (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue) { break }
        Start-Sleep -Seconds 2
    }
    if (-not (Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue)) {
        throw "Backend gagal start di port $Port. Cek log npm run dev."
    }
    Write-Host "      Backend siap." -ForegroundColor Green
}

try {
    $health = (Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/health" -TimeoutSec 5)
    Write-Host "      Health: $($health.status)" -ForegroundColor Green
} catch {
    Write-Warning "Health check gagal: $($_.Exception.Message)"
}

# 2. Ngrok dengan domain tetap
$running = $false
try {
    $tunnels = (Invoke-RestMethod -Uri 'http://127.0.0.1:4040/api/tunnels' -TimeoutSec 3).tunnels
    $running = $tunnels | Where-Object {
        $_.public_url -like "*$NgrokDomain*" -and $_.config.addr -match "${Port}$"
    }
    if (-not $running -and $tunnels) {
        Write-Warning "Ngrok aktif tetapi tidak mengarah ke port $Port. Tunnel akan dijalankan ulang."
        Get-Process -Name ngrok -ErrorAction SilentlyContinue | Stop-Process -Force
        Start-Sleep -Seconds 2
        $tunnels = $null
    }
} catch { }

if ($running) {
    Write-Host "[2/3] Ngrok sudah aktif: $NgrokDomain" -ForegroundColor Green
} else {
    Write-Host "[2/3] Menyalakan ngrok ke port $Port..." -ForegroundColor Yellow
    # Akun gratis dibatasi 3 sesi agent. Matikan sisa sesi agar domain tetap bisa dipakai.
    $stale = Get-Process -Name ngrok -ErrorAction SilentlyContinue
    if ($stale) {
        Write-Host "      Menghentikan $($stale.Count) sesi ngrok lama..." -ForegroundColor DarkGray
        $stale | Stop-Process -Force
        Start-Sleep -Seconds 2
    }
    Start-Process -FilePath (Get-Command ngrok.cmd).Source -ArgumentList 'http', "$Port", '--url', "https://$NgrokDomain" -WindowStyle Minimized
    $deadline = (Get-Date).AddSeconds(30)
    while ((Get-Date) -lt $deadline) {
        Start-Sleep -Seconds 2
        try {
            $t = (Invoke-RestMethod -Uri 'http://127.0.0.1:4040/api/tunnels' -TimeoutSec 2).tunnels
            if ($t | Where-Object { $_.public_url -like "*$NgrokDomain*" -and $_.config.addr -match "${Port}$" }) { $running = $true; break }
        } catch { }
    }
    if (-not $running) { throw "Ngrok gagal start. Pastikan authtoken valid dan domain milik akunmu (ngrok config check)." }
    Write-Host "      Ngrok siap." -ForegroundColor Green
}

try {
    Invoke-WebRequest -Uri "$ApiBaseUrl/api/health" -TimeoutSec 20 -Headers @{ 'ngrok-skip-browser-warning' = '1' } | Out-Null
    Write-Host "      Health publik OK: $ApiBaseUrl/api/health" -ForegroundColor Green
} catch {
    Write-Warning "Health publik gagal: $($_.Exception.Message)"
}

# 3. Build + install APK
if ($SkipInstall) {
    Write-Host '[3/3] Install dilewati (-SkipInstall).' -ForegroundColor DarkGray
    exit 0
}

$devices = (adb devices | Select-String 'device$').Count
if ($devices -eq 0) {
    Write-Warning 'Tidak ada HP terdeteksi. Sambungkan kabel USB, pilih "File Transfer", dan izinkan USB debugging.'
    Write-Host 'APK tetap dibangun; install manual setelah HP tersambung:' -ForegroundColor Yellow
    Write-Host "  adb install -r `"$FrontendDir\app\build\outputs\apk\debug\app-debug.apk`""
}

Write-Host "[3/3] Build + install APK (API_BASE_URL=$ApiBaseUrl)..." -ForegroundColor Yellow
Push-Location $FrontendDir
try {
    if ($devices -gt 0) {
        .\gradlew.bat :app:installDebug "-PAPI_BASE_URL=$ApiBaseUrl"
    } else {
        .\gradlew.bat :app:assembleDebug "-PAPI_BASE_URL=$ApiBaseUrl"
    }
} finally {
    Pop-Location
}

Write-Host 'Selesai.' -ForegroundColor Cyan
