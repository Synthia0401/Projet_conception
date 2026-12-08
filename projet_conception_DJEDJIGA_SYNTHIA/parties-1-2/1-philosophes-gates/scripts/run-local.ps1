# Partie 1 : lance le moniteur et N philosophes gates en local sous Windows (PowerShell), sans Docker.
#
#   .\scripts\run-local.ps1            # 5 philosophes
#   .\scripts\run-local.ps1 -N 3       # 3 philosophes
#   .\scripts\run-local.ps1 -Build     # recompile avant
#
# Arrêter : .\scripts\stop-local.ps1
param(
    [int]$N = 5,
    [switch]$Build
)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

if ($Build) { .\mvnw.cmd -q -DskipTests package }

$version = "0.0.1-SNAPSHOT"
$monitorJar = "monitor-service\target\monitor-service-$version.jar"
$philoJar   = "philosopher-service\target\philosopher-service-$version.jar"
foreach ($jar in @($monitorJar, $philoJar)) {
    if (-not (Test-Path $jar)) { throw "$jar introuvable : lance d'abord .\mvnw.cmd package (ou -Build)" }
}
New-Item -ItemType Directory -Force logs | Out-Null
$pids = @()

Write-Host "Moniteur..."
$env:PORT = 8080
$pids += (Start-Process java -PassThru -ArgumentList "-jar", $monitorJar -NoNewWindow `
    -RedirectStandardOutput logs\monitor.log -RedirectStandardError logs\monitor.err).Id

Start-Sleep 4

foreach ($i in 0..($N - 1)) {
    $env:PHILO_ID = $i; $env:PORT = 8090 + $i; $env:PHILO_COUNT = $N
    $env:PHILO_MODE = "SPOILED"
    $pids += (Start-Process java -PassThru -ArgumentList "-jar", $philoJar -NoNewWindow `
        -RedirectStandardOutput "logs\philo-$i.log" -RedirectStandardError "logs\philo-$i.err").Id
}

$pids | Set-Content logs\pids.txt

Write-Host ""
Write-Host "Partie 1 : $N philosophes gates (aucune fourchette partagee)"
Write-Host "Tableau de bord : http://localhost:8080"
Write-Host "Historique      : http://localhost:8080/api/history          (trie par horloge de Lamport)"
Write-Host "Un philosophe   : http://localhost:8090/api/status"
Write-Host "Arreter         : .\scripts\stop-local.ps1"
