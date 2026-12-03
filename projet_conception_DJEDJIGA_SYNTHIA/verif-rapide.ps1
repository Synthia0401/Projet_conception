# Verification rapide d'une sous-partie de la partie 3 (environ 40 s), verdict OK / KO.
# A lancer depuis le dossier partie3 :
#   powershell -ExecutionPolicy Bypass -File .\verif-rapide.ps1 -Version 3.1
#   powershell -ExecutionPolicy Bypass -File .\verif-rapide.ps1 -Version 3.2
#   powershell -ExecutionPolicy Bypass -File .\verif-rapide.ps1 -Version 3.3
#   powershell -ExecutionPolicy Bypass -File .\verif-rapide.ps1 -Version 3.4
param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("3.1", "3.2", "3.3", "3.4")]
    [string]$Version,
    [int]$Seconds = 25
)
$ErrorActionPreference = "Stop"

$dirs = @{
    "3.1" = "3.1-paire-sans-verrou"
    "3.2" = "3.2-paire-avec-verrou"
    "3.3" = "3.3-jetons"
    "3.4" = "3.4-zookeeper"
}
# Parametres nommes (table de hachage) : passes par nom au lanceur, pas par position
$runArgs = @{
    "3.1" = @{ Mode = "SUPERVISOR_PAIR"; Demo = "Race"; SupervisorMode = "NAIVE" }
    "3.2" = @{ Mode = "SUPERVISOR_PAIR"; Demo = "Race"; SupervisorMode = "LOCKED" }
    "3.3" = @{ Mode = "TOKEN" }
    "3.4" = @{ Mode = "ZOOKEEPER" }
}
$what = @{
    "3.1" = "paire sans verrou, pause de 200 ms dans le superviseur : on ATTEND des violations (course critique) et aucun blocage"
    "3.2" = "paire avec verrou, meme pause de 200 ms : on attend 0 violation et tout le monde mange"
    "3.3" = "jetons sans superviseur : 0 violation, tout le monde mange, horloges causales"
    "3.4" = "verrous ZooKeeper : 0 violation, tout le monde mange"
}

$results = @()
function Check($ok, $label) {
    if ($ok) { Write-Host "  [OK] $label" -ForegroundColor Green } else { Write-Host "  [KO] $label" -ForegroundColor Red }
    $script:results += $ok
}

$dir = Join-Path $PSScriptRoot $dirs[$Version]
Push-Location $dir
try {
    Write-Host "=== Verification $Version : $($what[$Version])" -ForegroundColor Cyan

    if (-not (Test-Path "philosopher-service\target\philosopher-service-0.0.1-SNAPSHOT.jar")) {
        Write-Host "Compilation (premiere fois, sans les tests)..."
        & .\mvnw.cmd -q -DskipTests package
        if ($LASTEXITCODE -ne 0) { throw "La compilation a echoue : lance .\mvnw.cmd package dans $dir pour voir l'erreur" }
    }

    if (Test-Path "logs\pids.txt") { & .\scripts\stop-local.ps1 | Out-Null }
    $launch = $runArgs[$Version]
    & .\scripts\run-local.ps1 @launch | Out-Null

    Write-Host "Demarrage des services..."
    $ready = $false
    for ($i = 0; $i -lt 60 -and -not $ready; $i++) {
        try { Invoke-RestMethod http://localhost:8094/actuator/health -TimeoutSec 2 | Out-Null; $ready = $true }
        catch { Start-Sleep 1 }
    }
    if (-not $ready) { throw "Les philosophes ne demarrent pas : regarde $dir\logs\philo-4.err" }

    Start-Sleep 3
    Invoke-RestMethod -Method Delete http://localhost:8080/api/events | Out-Null   # on oublie le demarrage
    Write-Host "Observation pendant $Seconds s..."
    Start-Sleep $Seconds

    # PowerShell 5 renvoie une liste JSON comme UN seul objet : ForEach-Object la deroule element par element
    $violations = @(Invoke-RestMethod http://localhost:8080/api/violations | ForEach-Object { $_ }).Count
    $stats = @(Invoke-RestMethod http://localhost:8080/api/stats | ForEach-Object { $_ })
    $meals = $stats | ForEach-Object { "P$($_.philosopherId)=$($_.meals)" }
    $minMeals = ($stats | ForEach-Object { [int]$_.meals } | Measure-Object -Minimum).Minimum
    Write-Host "  Repas : $($meals -join '  ')   |   violations : $violations"

    Check ($stats.Count -eq 5) "les 5 philosophes ont mange au moins une fois"
    Check ($minMeals -ge 2) "aucun interblocage ni famine (chacun a mange au moins 2 fois)"
    if ($Version -eq "3.1") {
        Check ($violations -gt 0) "la course critique est visible ($violations violations) : c'est le comportement attendu SANS verrou"
    } else {
        Check ($violations -eq 0) "exclusion mutuelle respectee (0 violation)"
    }
    if ($Version -in @("3.3", "3.4")) {
        try {
            $h = Invoke-RestMethod http://localhost:8080/api/handoffs
        } catch {
            Write-Host "  [INFO] /api/handoffs absent : ce dossier vient d'un ancien zip (analyse causale non verifiee)" -ForegroundColor Yellow
            $h = $null
        }
    }
    if ($h -ne $null) {
        Write-Host "  Passages de fourchette : $($h.handoffs), causaux : $($h.causal), non causaux : $($h.notCausal)"
        if ($Version -eq "3.3") {
            Check ($h.handoffs -gt 0 -and $h.notCausal -eq 0) "les horloges de Lamport suivent les jetons (tous les passages sont causaux)"
        }
    }
}
catch {
    Write-Host "  [KO] $($_.Exception.Message)" -ForegroundColor Red
    $results += $false
}
finally {
    if (Test-Path "logs\pids.txt") { & .\scripts\stop-local.ps1 | Out-Null }
    Pop-Location
}

if ($results.Count -gt 0 -and -not ($results -contains $false)) {
    Write-Host "=== $Version : VALIDEE" -ForegroundColor Green
} else {
    Write-Host "=== $Version : PROBLEME (envoie cette sortie)" -ForegroundColor Red
}
