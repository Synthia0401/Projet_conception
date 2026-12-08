# Arrête uniquement les services lancés par run-local.ps1 (PID notés dans logs\pids.txt).
# On évite "Get-Process java | Stop-Process" qui tuerait aussi le serveur Java de VS Code.
Set-Location (Join-Path $PSScriptRoot "..")
if (-not (Test-Path logs\pids.txt)) { Write-Host "Rien à arrêter (logs\pids.txt absent)."; exit }
Get-Content logs\pids.txt | ForEach-Object { Stop-Process -Id $_ -Force -ErrorAction SilentlyContinue }
Remove-Item logs\pids.txt
Write-Host "Services arrêtés."
