# Partie 3.1 – Les deux fourchettes en une requête, sans verrou

## Ce qui change par rapport à la partie 2

| | Partie 2 | Partie 3.1 |
|---|---|---|
| Demande | une fourchette, puis l'autre | **les deux en une requête** `POST /api/forks/pair/acquire` |
| Réponse du superviseur | accorde la fourchette si libre | **tout ou rien** : les deux si libres, sinon **rien** |
| Pendant l'attente | le philosophe **garde** la 1re fourchette | le philosophe ne détient **rien** |

**Superviseur** – `NaiveForkTable.acquirePair()` :
```java
if (owner[left] == FREE && owner[right] == FREE) {   // 1. vérifier
    pause();                                          //    (démo : élargit la fenêtre de course)
    owner[left] = p; owner[right] = p;                // 2. réserver
    return true;
}
return false;
```
**Philosophe** – `SupervisorPairStrategy` : demande la paire, si refus attend `retry-ms` et redemande ;
à la fin du repas `POST /api/forks/pair/release`.

## Ce qui est corrigé : l'interblocage

L'interblocage de la partie 2 nécessitait les 4 conditions de Coffman : exclusion mutuelle,
**détention et attente** (*hold and wait*), pas de réquisition, attente circulaire.
Le « tout ou rien » supprime la détention et attente : un philosophe refusé ne garde rien, donc
aucun cycle d'attente ne peut se former.

Test : `NaivePairTest$AllOrNothing.everyoneHungryAtOnceIsNoLongerADeadlock` – les 5 ont faim en même
temps : 2 mangent (P0 et P2), les 3 autres ne détiennent rien, puis le système progresse.

## Ce qui reste cassé : la course critique

Tomcat traite chaque requête dans un thread. « Vérifier F_i et F_i+1 » puis « réserver » n'est pas
atomique : P0 (F0+F1) et P1 (F1+F2) peuvent voir F1 libre en même temps et l'obtenir tous les deux.

Test : `NaivePairTest$Race.neighboursCanBothGetTheSharedFork` – avec une pause de 50 ms entre
vérification et réservation, F1 est accordée à P0 **et** à P1 dans 5 essais sur 5.
`stateHidesTheViolation` montre que l'état final du superviseur ne garde qu'un détenteur : la violation
est **invisible** dans `/api/forks`.

## Analyse des traces (nouveau)

Le moniteur reconstitue chaque repas `[EATING, DONE]` (le philosophe émet DONE *avant* de rendre ses
fourchettes) et cherche, pour chaque fourchette, deux repas de philosophes différents qui se chevauchent.

| Endpoint | Contenu |
|---|---|
| `GET http://localhost:8080/api/violations` | chevauchements (fourchette, philosophes, durée) |
| `GET http://localhost:8080/api/stats` | repas, attente moyenne et max par philosophe |

Sur le tableau de bord : cocher **Contrôles** → « Analyse des traces : N violation(s) ».
Hypothèse : tous les services sur la même machine (même horloge physique).

## Résultats mesurés (5 philosophes, services Spring réels, 25 s)

| Scénario | Violations | Repas (P0…P4) | Interblocage |
|---|---|---|---|
| Sans pause, tout le monde a faim en même temps (réflexion 0–50 ms, repas 50–100 ms) | **0** | 68 / 116 / 77 / 85 / 102 | non |
| Démo Race : pause 200 ms dans le superviseur | **152** | 30 / 29 / 28 / 33 / 32 | non |

Lecture :
- sans la pause, la course existe toujours mais n'apparaît presque jamais : un test « ça marche » ne
  prouve pas l'absence de course ;
- l'**équité** n'est pas garantie : P1 a mangé 116 fois, P0 68 fois. Rien n'empêche un philosophe de
  se faire doubler à chaque tentative (famine possible) ;
- l'attente active (une requête toutes les `retry-ms`) charge le superviseur.

## Reproduire

```powershell
.\mvnw.cmd clean package
.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR                  # fonctionnement normal
.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Deadlock   # plus d'interblocage
.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race       # violations
irm http://localhost:8080/api/violations | Measure-Object       # nombre de violations
irm http://localhost:8080/api/stats                              # équité
.\scripts\stop-local.ps1
```

Tests : `.\mvnw.cmd -pl supervisor-service -am test "-Dtest=NaivePairTest*" "-Dsurefire.failIfNoSpecifiedTests=false"`

## Vers la 3.2
Rendre « vérifier + réserver » **atomique** avec un verrou (section critique).
