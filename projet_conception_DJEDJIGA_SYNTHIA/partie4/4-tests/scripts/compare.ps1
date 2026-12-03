# Partie 3.4 : compare les solutions dans les mêmes conditions et écrit docs\resultats-comparaison.md
#   .\scripts\compare.ps1                      # 60 s par solution, fourchettes voisines
#   .\scripts\compare.ps1 -Seconds 120 -ForkRule RANDOM
param(
    [int]$Seconds = 60,
    [ValidateSet("NEIGHBORS", "RANDOM")]
    [string]$ForkRule = "NEIGHBORS",
    [int]$N = 5
)
$ErrorActionPreference = "Stop"
Set-Location (Join-Path $PSScriptRoot "..")

$runs = @(
    @{ Name = "3.2 Superviseur + verrou"; Mode = "SUPERVISOR_PAIR" },
    @{ Name = "3.3 Jetons";               Mode = "TOKEN" },
    @{ Name = "3.4 ZooKeeper";            Mode = "ZOOKEEPER" }
)
$rows = @()
foreach ($r in $runs) {
    Write-Host "=== $($r.Name) : $Seconds s ==="
    & .\scripts\run-local.ps1 -Mode $r.Mode -N $N -ForkRule $ForkRule -Fast | Out-Null
    Start-Sleep 10
    Invoke-RestMethod -Method Delete http://localhost:8080/api/events | Out-Null   # on ignore le démarrage
    Start-Sleep $Seconds
    $stats = Invoke-RestMethod http://localhost:8080/api/stats
    $viol = @(Invoke-RestMethod http://localhost:8080/api/violations).Count
    $meals = ($stats | ForEach-Object { $_.meals })
    $avg = [math]::Round((($stats | Measure-Object avgWaitMs -Average).Average), 0)
    $max = ($stats | Measure-Object maxWaitMs -Maximum).Maximum
    $msgs = "—"
    if ($r.Mode -eq "TOKEN") {
        $total = 0
        foreach ($i in 0..($N - 1)) {
            $st = (Invoke-RestMethod "http://localhost:$(8090 + $i)/api/token/state").stats
            $total += $st.requestsSent + $st.transfersSent + $st.doneSent
        }
        $sum = ($meals | Measure-Object -Sum).Sum
        if ($sum -gt 0) { $msgs = [math]::Round($total / $sum, 1) }
    }
    $rows += "| $($r.Name) | $viol | $($meals -join ' / ') | $(($meals | Measure-Object -Sum).Sum) | $avg | $max | $msgs |"
    & .\scripts\stop-local.ps1 | Out-Null
    Start-Sleep 3
}
$out = @(
    "# Résultats de comparaison ($(Get-Date -Format 'yyyy-MM-dd HH:mm'))",
    "",
    "$N philosophes, $Seconds s par solution, règle $ForkRule, réflexion 0–100 ms, repas 100–300 ms.",
    "",
    "| Solution | Violations | Repas P0…P$($N-1) | Total | Attente moy. (ms) | Attente max (ms) | Messages / repas |",
    "|---|---|---|---|---|---|---|"
) + $rows
$out | Set-Content docs\resultats-comparaison.md -Encoding UTF8
$out | ForEach-Object { Write-Host $_ }
Write-Host "`nÉcrit dans docs\resultats-comparaison.md"
