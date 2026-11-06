# Render diagram NETBOT ke PNG memakai Kroki (butuh koneksi internet).
# Jalankan dari root repo: pwsh docs/diagrams/render.ps1
$ErrorActionPreference = "Stop"

$here = $PSScriptRoot
$docs = Split-Path -Parent $here
$mdPath = Join-Path $docs "USER-DIAGRAM.md"

function Invoke-Kroki {
    param(
        [Parameter(Mandatory)] [string] $Kind,
        [Parameter(Mandatory)] [string] $Text,
        [Parameter(Mandatory)] [string] $OutFile
    )

    $body = [System.Text.Encoding]::UTF8.GetBytes($Text)
    Invoke-WebRequest -Uri "https://kroki.io/$Kind/png" `
        -Method Post `
        -Body $body `
        -ContentType "text/plain; charset=utf-8" `
        -OutFile $OutFile `
        -TimeoutSec 120
    Write-Host ("OK  {0}" -f (Split-Path -Leaf $OutFile))
}

# 1. Use case diagram (Graphviz DOT)
$dot = Get-Content (Join-Path $here "use-case-netbot.dot") -Raw
Invoke-Kroki -Kind "graphviz" -Text $dot -OutFile (Join-Path $here "use-case-netbot.png")

# 2. User journey (dua blok Mermaid pertama di USER-DIAGRAM.md)
$md = Get-Content $mdPath -Raw
$blocks = [regex]::Matches($md, '(?s)```mermaid\r?\n(.*?)```')
if ($blocks.Count -lt 2) {
    throw "Butuh minimal 2 blok mermaid di USER-DIAGRAM.md, ditemukan $($blocks.Count)."
}

Invoke-Kroki -Kind "mermaid" -Text $blocks[0].Groups[1].Value.Trim() `
    -OutFile (Join-Path $here "alur-mahasiswa.png")
Invoke-Kroki -Kind "mermaid" -Text $blocks[1].Groups[1].Value.Trim() `
    -OutFile (Join-Path $here "alur-admin.png")

Write-Host "Selesai. PNG ada di $here"
