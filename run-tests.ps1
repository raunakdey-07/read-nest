<#
  ReadNest - run every automated test, then make the report in the test-report folder (PDF, HTML, Markdown)

  How to run (PowerShell, from the project folder):
      .\run-tests.ps1                 # everything: backend + frontend unit + browser tests
      .\run-tests.ps1 -Backend        # only the backend (JUnit) tests
      .\run-tests.ps1 -Frontend       # only the frontend unit + browser tests
      .\run-tests.ps1 -Only TC-BKG    # only tests whose name contains this text (any part)

  If Windows blocks the script the first time:
      Set-ExecutionPolicy -Scope CurrentUser RemoteSigned

  Your real data is never touched: backend tests use a throwaway SQLite file + MongoDB database,
  browser tests use demo mode.
#>
param(
    [switch]$Backend,
    [switch]$Frontend,
    [string]$Only = ""
)

$ErrorActionPreference = "Continue"
$root = $PSScriptRoot
$runBackend = $Backend -or -not $Frontend
$runFrontend = $Frontend -or -not $Backend
$started = Get-Date
$rows = New-Object System.Collections.Generic.List[object]
$notes = New-Object System.Collections.Generic.List[string]

function Add-JUnitResults([string[]]$files, [string]$suite) {
    foreach ($f in $files) {
        if (-not (Test-Path $f)) { continue }
        try { [xml]$x = Get-Content $f -Raw -Encoding UTF8 } catch { continue }
        foreach ($tc in $x.SelectNodes("//testcase")) {
            $status = "PASS"; $msg = ""
            $fail = $tc.SelectSingleNode("failure"); if (-not $fail) { $fail = $tc.SelectSingleNode("error") }
            $skip = $tc.SelectSingleNode("skipped")
            if ($fail) { $status = "FAIL"; $msg = $fail.GetAttribute("message"); if (-not $msg) { $msg = $fail.InnerText } }
            elseif ($skip) { $status = "SKIP"; $msg = $skip.GetAttribute("message") }
            $name = $tc.GetAttribute("name")
            $ids = ([regex]::Matches($name, "TC-[A-Z]+-\d{3}") | ForEach-Object { $_.Value }) -join " "
            $msg = (($msg -replace "\s+", " ") -replace "\|", "/").Trim()
            if ($msg.Length -gt 300) { $msg = $msg.Substring(0, 300) + "..." }
            $rows.Add([pscustomobject]@{
                Suite = $suite; Status = $status; Ids = $ids
                Name = ($name -replace "\|", "/"); Group = ($tc.GetAttribute("classname") -replace "\|", "/"); Message = $msg
                Time = $tc.GetAttribute("time")
            })
        }
    }
}

Write-Host ""
Write-Host "ReadNest tests" -ForegroundColor Cyan
Write-Host "==============" -ForegroundColor Cyan

# ------------------------------------------------------------------ backend
if ($runBackend) {
    Write-Host "`n[1/3] Backend tests (JUnit)..." -ForegroundColor Yellow
    $mongo = $false
    try { $c = New-Object System.Net.Sockets.TcpClient; $c.Connect("localhost", 27017); $mongo = $c.Connected; $c.Close() } catch { }
    if (-not $mongo) {
        $notes.Add("MongoDB was not running, so the backend API tests were skipped. Start MongoDB and run again.")
        Write-Host "  MongoDB is not running on localhost:27017 - API tests will be skipped." -ForegroundColor Red
    }
    Push-Location (Join-Path $root "backend")
    Remove-Item -Recurse -Force "target\surefire-reports" -ErrorAction SilentlyContinue
    if (-not (Get-Command mvn -ErrorAction SilentlyContinue)) {
        $notes.Add("Maven (mvn) was not found, so the backend tests did not run.")
        Write-Host "  mvn not found. Install Maven or run the tests from VS Code." -ForegroundColor Red
    } else {
        mvn test 2>&1 | Tee-Object -Variable mvnOut
        if ($LASTEXITCODE -ne 0 -and -not (Test-Path "target\surefire-reports")) {
            $notes.Add("The backend did not compile or Maven failed before running tests. Last lines:`n" + (($mvnOut | Select-Object -Last 25) -join "`n"))
        }
    }
    Add-JUnitResults (Get-ChildItem "target\surefire-reports\TEST-*.xml" -ErrorAction SilentlyContinue | ForEach-Object FullName) "Backend"
    Pop-Location
}

# ------------------------------------------------------------------ frontend
if ($runFrontend) {
    Push-Location (Join-Path $root "frontend")
    New-Item -ItemType Directory -Force "test-results" | Out-Null
    if (-not (Test-Path "node_modules")) { Write-Host "  Installing frontend packages (first time)..."; npm install | Out-Null }

    Write-Host "`n[2/3] Frontend unit tests (Vitest)..." -ForegroundColor Yellow
    npx vitest run --reporter=default --reporter=junit --outputFile.junit=unit-results/unit-results.xml
    Add-JUnitResults @("unit-results\unit-results.xml") "Frontend unit"

    Write-Host "`n[3/3] Browser tests (Playwright, demo mode)..." -ForegroundColor Yellow
    if (-not (Test-Path "$env:LOCALAPPDATA\ms-playwright")) { Write-Host "  Installing the test browser (first time)..."; npx playwright install chromium | Out-Null }
    $pwArgs = @("playwright", "test")
    if ($Only) { $pwArgs += @("-g", $Only) }
    npx @pwArgs
    Add-JUnitResults @("test-results\e2e-results.xml") "Browser"
    Pop-Location
}

# ------------------------------------------------------------------ test report (PDF + HTML + Markdown)
Write-Host "`nMaking the test report..." -ForegroundColor Yellow
Push-Location (Join-Path $root "frontend")
node scripts/test-report.mjs
Pop-Location
foreach ($n in $notes) { Write-Host "NOTE: $n" -ForegroundColor Red }
Write-Host "Open test-report\ReadNest-Test-Report.pdf in the project folder." -ForegroundColor Cyan
