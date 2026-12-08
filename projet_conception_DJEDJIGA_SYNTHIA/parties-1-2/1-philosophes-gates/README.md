# Dîner des philosophes en microservices — version 1 (philosophes gâtés)

> Partie 1 du sujet : N philosophes indépendants, **aucune ressource partagée**, tout le monde peut
> manger en même temps. Un moniteur reçoit les événements `HUNGRY`, `EATING`, `DONE`, horodatés par
> une **horloge de Lamport**, reconstruit l'historique et affiche un tableau de bord.
> Détails : `docs/partie1-philosophes-gates.md`.

Projet Maven multi-modules, Spring Boot 4.1 / Java 21.

## Structure

```
1-philosophes-gates/
├── pom.xml                 POM parent (3 modules)
├── common/                 horloge de Lamport + format des événements (pas une appli)
├── monitor-service/        reçoit les événements + tableau de bord        → port 8080
├── philosopher-service/    UN philosophe = UNE instance                    → ports 8090 + id
├── docs/                   explications de la partie 1
└── scripts/                run-local.ps1 / stop-local.ps1 (Windows)
```

## Lancer (Windows, dans ce dossier)

```powershell
.\mvnw.cmd clean package                                    # compile + tests
powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```

| Adresse | Contenu |
|---|---|
| http://localhost:8080 | tableau de bord (état de chaque philosophe) |
| http://localhost:8080/api/history | historique trié par (horloge de Lamport, id) |
| http://localhost:8080/api/stats | repas et temps d'attente par philosophe |
| http://localhost:8090/api/status | état du philosophe 0 (horloge, repas…) |

## Tests

```powershell
.\mvnw.cmd test
```
- `LamportClockTest` : `tick()` = H+1, réception = max(H, T)+1, pas de tick perdu en concurrence.
- `EventStoreTest` : l'historique est trié par horloge logique, égalité départagée par l'id.
- `TraceAnalyzerTest` : le moniteur sait détecter deux repas qui se chevauchent sur une fourchette.
- `PhilosopherApplicationTests` : le service démarre.
