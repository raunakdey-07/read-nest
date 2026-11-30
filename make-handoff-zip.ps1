<#
  ReadNest - make a CLEAN zip of the project for the cloud engineer (or for GitHub upload).

  Leaves out everything that is built, downloaded or private:
    node_modules, target, bin, dist, .idea, test results and reports,
    backend/data (the SQLite database + backups), backend/uploads (KYC documents, photos), *.db, .env, *.log

  How to run (PowerShell, from the project folder):
      .\make-handoff-zip.ps1                       # -> ..\ReadNest-handoff-<date>.zip
      .\make-handoff-zip.ps1 -Out C:\temp\rn.zip   # somewhere else

  If Windows blocks the script the first time:
      Set-ExecutionPolicy -Scope CurrentUser RemoteSigned
#>
param(
    [string]$Out = ""
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
$name = Split-Path $root -Leaf
if (-not $Out) { $Out = Join-Path (Split-Path $root -Parent) ("ReadNest-handoff-" + (Get-Date -Format "yyyy-MM-dd") + ".zip") }

# folders skipped wherever they are, and files skipped by name pattern
$skipDirs = @("node_modules", "target", "bin", "dist", ".idea", ".git", "test-results", "unit-results",
              "deploy-results", "test-report", "playwright-report", "e2e-output", "__pycache__", ".gradle")
$skipPaths = @("backend\data", "backend\uploads")
# (frontend/.env.student, .env.owner, .env.admin are kept: they only say which app to build, no secrets)
$skipFiles = @("*.db", "*.db-journal", "*.db-wal", "*.db-shm", ".env", "*.local", "*.log", ".DS_Store", "Thumbs.db",
               "TEST-RESULTS.md")

function Skip([string]$rel) {
    $parts = $rel -split '[\\/]'
    if ($parts.Length -gt 1) {
        foreach ($p in $parts[0..($parts.Length - 2)]) { if ($skipDirs -contains $p) { return $true } }
    }
    foreach ($p in $skipPaths) { if ($rel -like "$p\*" -or $rel -like ($p -replace '\\', '/') + "/*") { return $true } }
    $leaf = $parts[-1]
    foreach ($f in $skipFiles) { if ($leaf -like $f) { return $true } }
    return $false
}

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
if (Test-Path $Out) { Remove-Item $Out -Force }

$files = Get-ChildItem -Path $root -Recurse -File -Force | ForEach-Object {
    $rel = $_.FullName.Substring($root.Length).TrimStart('\', '/')
    if (-not (Skip $rel)) { [pscustomobject]@{ Full = $_.FullName; Rel = $rel; Size = $_.Length } }
}

$zip = [System.IO.Compression.ZipFile]::Open($Out, [System.IO.Compression.ZipArchiveMode]::Create)
try {
    foreach ($f in $files) {
        $entry = "$name/" + ($f.Rel -replace '\\', '/')
        [void][System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, $f.Full, $entry, [System.IO.Compression.CompressionLevel]::Optimal)
    }
} finally {
    $zip.Dispose()
}

$mb = [math]::Round((Get-Item $Out).Length / 1MB, 1)
$total = ($files | Measure-Object).Count
Write-Host ""
Write-Host "Clean zip ready: $Out" -ForegroundColor Green
Write-Host "  $total files, $mb MB (no node_modules, target, databases, uploads or test results)"
# a last safety check: nothing private slipped in
$bad = $files | Where-Object { $_.Rel -match '\.db$' -or $_.Rel -match '(^|[\\/])\.env$' -or $_.Rel -match '[\\/]uploads[\\/]kyc' }
if ($bad) { Write-Host "  WARNING: check these files before sharing:" -ForegroundColor Yellow; $bad | ForEach-Object { "    " + $_.Rel } }
