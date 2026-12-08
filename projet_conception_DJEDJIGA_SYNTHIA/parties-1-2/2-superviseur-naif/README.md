# Dîner des philosophes en microservices — version 2 (superviseur naïf)

> Partie 1 + **partie 2** du sujet : un `supervisor-service` gère les fourchettes. Le philosophe Pi
> demande s'il peut avoir Fi, la prend, puis recommence pour F(i+1). Le superviseur se contente
> d'attribuer une fourchette libre et d'accepter sa libération, **sans contrôle global ni verrou**.
> Les failles sont recensées par des tests : `docs/partie2-failles.md`.

Projet Maven multi-modules, Spring Boot 4.1 / Java 21.

## Structure

```
2-superviseur-naif/
├── pom.xml                 POM parent (4 modules)
├── common/                 horloge de Lamport, événements, réponse du superviseur
├── monitor-service/        reçoit les événements + tableau de bord         → port 8080
├── supervisor-service/     état des fourchettes (NaiveForkTable)            → port 8081
├── philosopher-service/    UN philosophe = UNE instance                     → ports 8090 + id
├── docs/partie2-failles.md implémentation + failles recensées
└── scripts/                run-local.ps1 / stop-local.ps1 (Windows)
```

| `PHILO_MODE` | Partie | Classe |
|---|---|---|
| `SPOILED` | 1 | `SpoiledStrategy` |
| `SUPERVISOR_ONE_BY_ONE` | 2 | `SupervisorOneByOneStrategy` |

## API du superviseur

| Endpoint | Rôle |
|---|---|
| `GET /api/forks` | état de toutes les fourchettes (-1 = libre, sinon id du détenteur) |
| `GET /api/forks/{f}/available` | la fourchette est-elle libre ? |
| `POST /api/forks/{f}/acquire?philosopherId=p` | l'attribuer si elle est libre |
| `POST /api/forks/{f}/release?philosopherId=p` | accepter sa libération |

## Lancer (Windows, dans ce dossier)

```powershell
.\mvnw.cmd clean package
powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1                   # fonctionnement normal
powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1 -Demo Deadlock    # faille : interblocage
powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1 -Demo Race        # faille : fourchette donnée deux fois
powershell -ExecutionPolicy Bypass -File .\scripts\stop-local.ps1
```
Tableau de bord http://localhost:8080 (cocher **Contrôles**), fourchettes http://localhost:8081/api/forks.
En interblocage, `/api/forks` affiche `{"0":0,"1":1,"2":2,"3":3,"4":4}` : chaque Pi tient Fi et attend F(i+1).

## Tests

```powershell
.\mvnw.cmd test
```
- `NaiveForkTableTest$Normal` : ce que le superviseur fait correctement.
- `NaiveForkTableTest$Failles` : 6 tests qui **passent quand la faille existe** (course critique,
  interblocage, libération par un autre, accaparement, réponse périmée, famine).
- `SupervisorOneByOneStrategyTest` (Mockito) : ordre des appels du philosophe, nouvelles tentatives,
  attente infinie de la 2e fourchette en gardant la 1re.
- Tests de la partie 1 : `LamportClockTest`, `EventStoreTest`, `TraceAnalyzerTest`.
