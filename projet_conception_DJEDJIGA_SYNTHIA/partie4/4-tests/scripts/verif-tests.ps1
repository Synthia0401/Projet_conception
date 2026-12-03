# Partie 4 : lance les tests par categorie et affiche un tableau OK / KO par classe de test.
#   powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie unit          (~1 min)
#   powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie concurrency
#   powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie integration
#   powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie resilience
#   powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1                         (tout, ~4 min)
param(
    [ValidateSet("unit", "integration", "concurrency", "resilience", "all")]
    [string]$Categorie = "all"
)
Set-Location (Join-Path $PSScriptRoot "..")
New-Item -ItemType Directory -Force logs | Out-Null

# anciens rapports supprimes pour ne lire que ceux de cette execution
Get-ChildItem -Directory -Recurse -Filter surefire-reports -ErrorAction SilentlyContinue | Remove-Item -Recurse -Force

$mvnArgs = @("test")
if ($Categorie -ne "all") { $mvnArgs += "-Dgroups=$Categorie" }
$log = "logs\tests-$Categorie.log"
Write-Host "Tests '$Categorie' en cours (sortie complete dans $log)..." -ForegroundColor Cyan
& .\mvnw.cmd @mvnArgs *> $log
$code = $LASTEXITCODE

$rows = @()
Get-ChildItem -Recurse -Filter "*.txt" -Path . -ErrorAction SilentlyContinue |
    Where-Object { $_.DirectoryName -like "*surefire-reports*" } | ForEach-Object {
        $txt = Get-Content $_.FullName -Raw
        if ($txt -match "Tests run: (\d+), Failures: (\d+), Errors: (\d+), Skipped: (\d+)") {
            $rows += [pscustomobject]@{
                Classe  = $_.BaseName -replace '^fr\.cytech\.philosophes\.', ''
                Lances  = [int]$Matches[1]
                Echecs  = [int]$Matches[2] + [int]$Matches[3]
                Ignores = [int]$Matches[4]
            }
        }
    }

if ($rows.Count -eq 0) {
    Write-Host "Aucun rapport de test : la compilation a probablement echoue. Regarde $log (cherche ERROR)." -ForegroundColor Red
    exit 1
}
foreach ($r in $rows | Sort-Object Classe) {
    $color = if ($r.Echecs -gt 0) { "Red" } else { "Green" }
    $flag = if ($r.Echecs -gt 0) { "[KO]" } else { "[OK]" }
    Write-Host ("{0} {1,-70} {2,3} lances  {3,2} echecs  {4,2} ignores" -f $flag, $r.Classe, $r.Lances, $r.Echecs, $r.Ignores) -ForegroundColor $color
}
$total = ($rows | Measure-Object Lances -Sum).Sum
$fails = ($rows | Measure-Object Echecs -Sum).Sum
Write-Host ""
if ($code -eq 0 -and $fails -eq 0) {
    Write-Host "=== $Categorie : $total tests, 0 echec : OK" -ForegroundColor Green
} else {
    Write-Host "=== $Categorie : $fails echec(s) sur $total. Detail dans $log (cherche FAIL ou ERROR)" -ForegroundColor Red
}
Select-String -Path $log -Pattern '^\[(4\.|3\.)' | ForEach-Object { Write-Host "  $($_.Line)" }
