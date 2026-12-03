# Partie 3.3 : affiche l'état du protocole de chaque philosophe (jetons, transferts en cours, demande, files, messages)
param([int]$N = 5)
foreach ($i in 0..($N - 1)) {
    try {
        $s = Invoke-RestMethod "http://localhost:$(8090 + $i)/api/token/state" -TimeoutSec 2
        $q = ($s.queues.PSObject.Properties | ForEach-Object { "$($_.Name)=[$($_.Value -join ',')]" }) -join ' '
        Write-Host ("P{0}  jetons=[{1}]  en transit=[{2}]  mange={3}  demande={4}  files: {5}" -f `
            $i, ($s.tokens -join ','), ($s.inTransit -join ','), $s.eating, $s.myRequest, $q)
        Write-Host ("     messages : {0}" -f (($s.stats.PSObject.Properties | ForEach-Object { "$($_.Name)=$($_.Value)" }) -join '  '))
    } catch {
        Write-Host "P$i injoignable"
    }
}
