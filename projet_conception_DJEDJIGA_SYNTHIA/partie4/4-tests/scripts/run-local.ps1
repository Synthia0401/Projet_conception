# Lance tout en local sous Windows (PowerShell), sans Docker.
#
#   .\scripts\run-local.ps1                          # partie 1
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE          # partie 2
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE -Demo Deadlock
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE -Demo Race
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR                   # partie 3.1 (superviseur NAIVE)
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race -SupervisorMode NAIVE   # 3.1 : course critique
#   .\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race        # 3.2 : verrou (LOCKED, défaut) -> 0 violation
#   .\scripts\run-local.ps1 -Mode TOKEN                             # 3.3 : jetons, sans superviseur
#   .\scripts\run-local.ps1 -Mode TOKEN -ForkRule RANDOM            # 3.3 : deux fourchettes quelconques
#   .\scripts\run-local.ps1 -Mode ZOOKEEPER                         # 3.4 : verrous ZooKeeper (serveur embarqué lancé)
#   .\scripts\run-local.ps1 -Mode ZOOKEEPER -ZkConnect monserveur:2181 -NoEmbeddedZk   # ZooKeeper externe
#   ... -Fast                                                          # repas/réflexions courts (comparaisons)
#   .\scripts\run-local.ps1 -Build                    # recompile avant
#
# Arrêter : .\scripts\stop-local.ps1
param(
    [string]$Mode = "SPOILED",
    [int]$N = 5,
    [ValidateSet("None", "Deadlock", "Race")]
    [string]$Demo = "None",
    [string]$SupervisorMode = "LOCKED",
    [ValidateSet("NEIGHBORS", "RANDOM")]
    [string]$ForkRule = "NEIGHBORS",
    [string]$ZkConnect = "localhost:2181",
    [switch]$NoEmbeddedZk,
    [switch]$Fast,
    [switch]$Build
)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if ($Build) { .\mvnw.cmd -q -DskipTests package }

$version = "0.0.1-SNAPSHOT"
$monitorJar    = "monitor-service\target\monitor-service-$version.jar"
$supervisorJar = "supervisor-service\target\supervisor-service-$version.jar"
$philoJar      = "philosopher-service\target\philosopher-service-$version.jar"
$zkJar         = "zookeeper-server\target\zookeeper-server-$version.jar"
foreach ($jar in @($monitorJar, $supervisorJar, $philoJar, $zkJar)) {
    if (-not (Test-Path $jar)) { throw "$jar introuvable : lance d'abord .\mvnw.cmd package (ou -Build)" }
}
New-Item -ItemType Directory -Force logs | Out-Null
$pids = @()

$peers = (0..($N - 1) | ForEach-Object { "http://localhost:$(8090 + $_)" }) -join ","

# --- Réglages des démos de la partie 2 ---
$raceDelay = 0
$think = @(500, 2000); $eat = @(500, 1500); $between = 0
if ($Fast) { $think = @(0, 100); $eat = @(100, 300) }
switch ($Demo) {
    # Tout le monde a faim presque en même temps et attend avant la 2e fourchette => cycle
    "Deadlock" { $think = @(0, 50); $eat = @(50, 100); $between = 300 }
    # Le superviseur fait une pause entre "libre ?" et "prise" => fourchette accordée deux fois
    "Race"     { $raceDelay = 200; $think = @(0, 100); $eat = @(300, 600) }
}

Write-Host "Moniteur..."
$env:PORT = 8080
$pids += (Start-Process java -PassThru -ArgumentList "-Xmx256m", "-jar", $monitorJar -NoNewWindow `
    -RedirectStandardOutput logs\monitor.log -RedirectStandardError logs\monitor.err).Id

if ($Mode -eq "ZOOKEEPER" -and -not $NoEmbeddedZk) {
    Write-Host "ZooKeeper embarqué sur le port 2181..."
    $env:ZK_PORT = 2181
    $pids += (Start-Process java -PassThru -ArgumentList "-Xmx256m", "-jar", $zkJar -NoNewWindow `
        -RedirectStandardOutput logs\zookeeper.log -RedirectStandardError logs\zookeeper.err).Id
}

if ($Mode -in @("TOKEN", "ZOOKEEPER")) {
    Write-Host "Mode $Mode : pas de superviseur."
} else {
    Write-Host "Superviseur ($SupervisorMode, race-delay=$raceDelay ms)..."
    $env:PORT = 8081; $env:PHILO_COUNT = $N; $env:SUPERVISOR_MODE = $SupervisorMode; $env:RACE_DELAY_MS = $raceDelay
    $pids += (Start-Process java -PassThru -ArgumentList "-Xmx256m", "-jar", $supervisorJar -NoNewWindow `
        -RedirectStandardOutput logs\supervisor.log -RedirectStandardError logs\supervisor.err).Id
}

Start-Sleep 6

foreach ($i in 0..($N - 1)) {
    $env:PHILO_ID = $i; $env:PORT = 8090 + $i; $env:PHILO_COUNT = $N
    $env:PHILO_MODE = $Mode; $env:PHILO_PEERS = $peers
    $env:THINK_MIN_MS = $think[0]; $env:THINK_MAX_MS = $think[1]
    $env:EAT_MIN_MS = $eat[0]; $env:EAT_MAX_MS = $eat[1]
    $env:BETWEEN_FORKS_MS = $between
    $env:FORK_RULE = $ForkRule
    $env:ZK_CONNECT = $ZkConnect
    $pids += (Start-Process java -PassThru -ArgumentList "-Xmx256m", "-jar", $philoJar -NoNewWindow `
        -RedirectStandardOutput "logs\philo-$i.log" -RedirectStandardError "logs\philo-$i.err").Id
}

$pids | Set-Content logs\pids.txt

Write-Host ""
Write-Host "Mode $Mode, $N philosophes, demo=$Demo"
Write-Host "Tableau de bord : http://localhost:8080   (cocher 'Contrôles')"
Write-Host "Analyse traces  : http://localhost:8080/api/violations   et   /api/stats"
Write-Host "Fourchettes     : http://localhost:8081/api/forks"
Write-Host "Logs            : .\logs\   (ex : Get-Content logs\philo-0.log -Wait)"
Write-Host "Arrêter         : .\scripts\stop-local.ps1"
