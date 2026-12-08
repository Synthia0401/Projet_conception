# Partie 2 : lance le moniteur, le superviseur naif et N philosophes en local sous Windows (PowerShell).
#
#   .\scripts\run-local.ps1                        # partie 2, fonctionnement normal
#   .\scripts\run-local.ps1 -Demo Deadlock         # faille : interblocage (chaque Pi tient Fi)
#   .\scripts\run-local.ps1 -Demo Race             # faille : meme fourchette donnee a deux philosophes
#   .\scripts\run-local.ps1 -Mode SPOILED          # rejouer la partie 1
#   .\scripts\run-local.ps1 -Build                 # recompile avant
#
# Arrêter : .\scripts\stop-local.ps1
param(
    [ValidateSet("SPOILED", "SUPERVISOR_ONE_BY_ONE")]
    [string]$Mode = "SUPERVISOR_ONE_BY_ONE",
    [int]$N = 5,
    [ValidateSet("None", "Deadlock", "Race")]
    [string]$Demo = "None",
    [switch]$Build
)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if ($Build) { .\mvnw.cmd -q -DskipTests package }

$version = "0.0.1-SNAPSHOT"
$monitorJar    = "monitor-service\target\monitor-service-$version.jar"
$supervisorJar = "supervisor-service\target\supervisor-service-$version.jar"
$philoJar      = "philosopher-service\target\philosopher-service-$version.jar"
foreach ($jar in @($monitorJar, $supervisorJar, $philoJar)) {
    if (-not (Test-Path $jar)) { throw "$jar introuvable : lance d'abord .\mvnw.cmd package (ou -Build)" }
}
New-Item -ItemType Directory -Force logs | Out-Null
$pids = @()

# --- Réglages des démos ---
$raceDelay = 0
$think = @(500, 2000); $eat = @(500, 1500); $between = 0
switch ($Demo) {
    # Tout le monde a faim presque en même temps et attend avant la 2e fourchette => cycle
    "Deadlock" { $think = @(0, 50); $eat = @(50, 100); $between = 300 }
    # Le superviseur fait une pause entre "libre ?" et "prise" => fourchette accordée deux fois
    "Race"     { $raceDelay = 200; $think = @(0, 100); $eat = @(300, 600) }
}

Write-Host "Moniteur..."
$env:PORT = 8080
$pids += (Start-Process java -PassThru -ArgumentList "-jar", $monitorJar -NoNewWindow `
    -RedirectStandardOutput logs\monitor.log -RedirectStandardError logs\monitor.err).Id

Write-Host "Superviseur naif (race-delay=$raceDelay ms)..."
$env:PORT = 8081; $env:PHILO_COUNT = $N; $env:RACE_DELAY_MS = $raceDelay
$pids += (Start-Process java -PassThru -ArgumentList "-jar", $supervisorJar -NoNewWindow `
    -RedirectStandardOutput logs\supervisor.log -RedirectStandardError logs\supervisor.err).Id

Start-Sleep 6

foreach ($i in 0..($N - 1)) {
    $env:PHILO_ID = $i; $env:PORT = 8090 + $i; $env:PHILO_COUNT = $N
    $env:PHILO_MODE = $Mode
    $env:THINK_MIN_MS = $think[0]; $env:THINK_MAX_MS = $think[1]
    $env:EAT_MIN_MS = $eat[0]; $env:EAT_MAX_MS = $eat[1]
    $env:BETWEEN_FORKS_MS = $between
    $pids += (Start-Process java -PassThru -ArgumentList "-jar", $philoJar -NoNewWindow `
        -RedirectStandardOutput "logs\philo-$i.log" -RedirectStandardError "logs\philo-$i.err").Id
}

$pids | Set-Content logs\pids.txt

Write-Host ""
Write-Host "Mode $Mode, $N philosophes, demo=$Demo"
Write-Host "Tableau de bord : http://localhost:8080   (cocher 'Controles')"
Write-Host "Analyse traces  : http://localhost:8080/api/violations   et   /api/stats"
Write-Host "Fourchettes     : http://localhost:8081/api/forks"
Write-Host "Logs            : .\logs\   (ex : Get-Content logs\philo-0.log -Wait)"
Write-Host "Arreter         : .\scripts\stop-local.ps1"
