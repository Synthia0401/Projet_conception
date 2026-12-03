# Partie 3.2 – Section critique avec verrou

## Le problème (rappel 3.1)
« Vérifier F_i et F_i+1 » puis « réserver » est exécuté par plusieurs threads Tomcat en parallèle :
deux philosophes voisins peuvent obtenir la fourchette commune.

## La solution : une section critique
Une **section critique** est un morceau de code qui accède à une ressource partagée (ici le tableau
`owner`) et ne doit être exécuté que par un thread à la fois. On l'entoure d'un verrou :

```java
lock.lock();                                   // début de la section critique
try {
    if (owner[l] != FREE || owner[r] != FREE) return false;   // vérifier
    owner[l] = p; owner[r] = p;                                // réserver
    return true;
} finally {
    lock.unlock();                             // toujours rendu, même sur exception
}
```
Toutes les méthodes qui lisent ou écrivent `owner` passent par le même verrou, **y compris la lecture**
(`snapshot()`, `isAvailable()`), sinon on peut observer une paire à moitié réservée.

Le superviseur de cette version démarre en `LOCKED` par défaut (`SUPERVISOR_MODE=NAIVE` pour revenir à 3.1).

## Choix du verrou

| Solution | Pour | Contre |
|---|---|---|
| `synchronized` | le plus simple, impossible d'oublier de déverrouiller | pas de timeout, pas de mode équitable |
| **`ReentrantLock(true)` global (retenu)** | `try/finally` explicite, mode **équitable** (FIFO entre threads), `tryLock(timeout)` possible | toutes les demandes sont sérialisées, même sans fourchette commune |
| Un verrou par fourchette | P0 (F0,F1) et P2 (F2,F3) en parallèle | il faut toujours verrouiller dans l'ordre croissant des numéros, sinon **interblocage entre threads du superviseur** |

Le verrou global suffit : la section critique dure quelques microsecondes.

## Failles de la partie 2 corrigées au passage
- on ne peut rendre que ce qu'on détient (`release`, `releasePair`) → faille 3 ;
- une paire doit contenir deux fourchettes distinctes et valides.

## Tests (`LockedForkTableTest`)

| Test | Ce qu'il vérifie |
|---|---|
| `neighboursNeverBothGetTheSharedFork` | scénario exact de `NaivePairTest$Race` (pause 50 ms) : **un seul** obtient F1, 5 tours sur 5 |
| `singleForkGrantedOnlyOnce` | scénario de la faille 1 (partie 2) : 10 threads → **1** attribution |
| `stressNoForkEverUsedTwice` | 5 threads × 300 repas, marquage des fourchettes en cours d'utilisation → **0** violation |
| `sameStressBreaksTheNaiveVersion` | **témoin** : le même stress sur la version naïve trouve des violations (397 lors de notre exécution) → le test est capable de détecter la course |
| `cannotReleaseSomeoneElsesFork`, `releasePairOnlyFreesOwnForks` | failles 3 corrigées |
| `waitingPhilosopherCanStillBeOvertaken` | **limite** : P1 refusé 100 fois de suite pendant que P0 reprend ses fourchettes |

Le test témoin est important : un test de concurrence qui passe ne prouve rien s'il n'a jamais été
capable d'échouer.

## Résultats mesurés (services Spring réels, 5 philosophes, 25 s)

| Scénario | 3.1 (NAIVE) | 3.2 (LOCKED) |
|---|---|---|
| Démo Race (pause 200 ms) | **152 violations** | **0 violation** |
| Faim simultanée, sans pause | 0 violation | 0 violation |

Équité en 3.2, démo Race : repas P0…P4 = 14 / 16 / **7** / 23 / 8, attente max de P2 = **8 s**.
Sans pause : 115 / 69 / 88 / 111 / 75.

## Ce qui reste
- **Équité / famine** : le verrou est équitable entre *threads*, pas entre *philosophes*. Aucune file
  d'attente des demandes : un philosophe peut être doublé indéfiniment (mesuré ci-dessus).
- **Point unique de défaillance** : si le superviseur tombe, plus personne ne mange.
- **Attente active** : chaque philosophe refusé redemande toutes les `retry-ms`.
- **Passage à l'échelle** : toutes les demandes passent par un seul service et un seul verrou.

→ Partie 3.3 : supprimer le superviseur, file d'attente ordonnée par horloges de Lamport.

## Reproduire
```powershell
.\mvnw.cmd clean package
.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race                          # LOCKED : 0 violation
.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race -SupervisorMode NAIVE    # comparaison 3.1
irm http://localhost:8080/api/violations | Measure-Object
irm http://localhost:8080/api/stats
.\scripts\stop-local.ps1
```
Tests : `.\mvnw.cmd -pl supervisor-service -am test "-Dtest=LockedForkTableTest*" "-Dsurefire.failIfNoSpecifiedTests=false"`
