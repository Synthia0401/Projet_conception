# Dîner des philosophes en microservices — version 4 (tests)

> Cette version = parties 1 à 3.4 + **partie 4** : tests rangés par catégorie (`@Tag` unit / integration /
> concurrency / resilience), tests MockMvc + Mockito des API, `@SpringBootTest`, concurrence et résilience
> en vrai HTTP (injection de pannes). Stratégie et résultats : `docs/partie4-tests.md`.
> Lancer : `powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie unit`

Projet Maven multi-modules, Spring Boot 4.1 / Java 21.

## Structure

```
projet2/
├── pom.xml                  POM parent (liste des modules)
├── common/                  code partagé : événements, DTO, horloge logique (pas une appli)
├── monitor-service/         reçoit HUNGRY/EATING/DONE + tableau de bord   → port 8080
├── supervisor-service/      gère l'état des fourchettes (parties 2 et 3)   → port 8081
├── philosopher-service/     UN philosophe = UNE instance                    → ports 8090 + id
├── zookeeper-server/        ZooKeeper embarqué pour la démo 3.4             → port 2181
├── docs/                    rapport + conception du protocole
├── scripts/run-local.sh     lance tout en local sans Docker
├── Dockerfile               image générique (ARG MODULE)
├── docker-compose.yml       monitor + supervisor + 5 philosophes (+ ZooKeeper/Kafka commentés)
├── k8s/                     manifests Kubernetes (partie 6)
└── .github/workflows/ci.yml build + tests à chaque push
```

## Principe du philosopher-service

La boucle `Penser → Avoir faim → Manger → Penser` est écrite une seule fois dans
`core/Philosopher.java`. Ce qui change d'une partie à l'autre, c'est **comment on obtient les
fourchettes** : c'est une `ForkStrategy`, choisie avec `philosopher.mode` :

| `PHILO_MODE`            | Partie | Classe                         |
|-------------------------|--------|--------------------------------|
| `SPOILED`               | 1      | `SpoiledStrategy`              |
| `SUPERVISOR_ONE_BY_ONE` | 2      | `SupervisorOneByOneStrategy`   |
| `SUPERVISOR_PAIR`       | 3.1/3.2| `SupervisorPairStrategy` (+ `SUPERVISOR_MODE=NAIVE` puis `LOCKED`) |
| `TOKEN`                 | 3.3    | `TokenStrategy` → `token/TokenProtocolService` |
| `ZOOKEEPER`             | 3.4    | `ZookeeperStrategy`            |

## Lancer

```powershell
.\mvnw.cmd clean package                                          # build + tests
.\scripts\run-local.ps1                                            # partie 1 (Windows)
.\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE                # partie 2
.\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE -Demo Deadlock # partie 2 : interblocage
.\scripts\run-local.ps1 -Mode SUPERVISOR_ONE_BY_ONE -Demo Race     # partie 2 : course critique
.\scripts\stop-local.ps1
```
Si PowerShell refuse les scripts : `powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1 ...`

Linux / macOS : `./scripts/run-local.sh SPOILED 5`. Docker : `docker compose up --build`.
Tableau de bord : http://localhost:8080 — état d'un philosophe : `GET http://localhost:8090/api/status`.

## Roadmap (tout ce qui reste à faire est marqué `TODO`)

- [x] **Partie 1** : horloge de Lamport, historique (ordre total de Lamport), tableau de bord.
- [x] **Partie 2** : `NaiveForkTable` + `SupervisorOneByOneStrategy`, failles recensées dans
      `NaiveForkTableTest` et `docs/partie2-failles.md`.
- [x] **Partie 3.1** : `NaiveForkTable.acquirePair` + `SupervisorPairStrategy`, course critique démontrée
      (`NaivePairTest`), analyse exacte des traces dans le moniteur (`/api/violations`, `/api/stats`).
- [x] **Partie 3.2** : `LockedForkTable` (ReentrantLock équitable), `LockedForkTableTest` (stress + témoin naïf).
- [x] **Partie 3.3** : protocole dans `docs/protocole-jetons.md`, `TokenProtocolService`, tests unitaires,
      simulation (pertes, doublons, pannes), intégration HTTP avec 4 applications Spring Boot.
- [x] **Partie 3.4** : `ZookeeperStrategy` (InterProcessMultiLock), ZooKeeper embarqué, `ZookeeperStrategyTest`,
      comparaison (`docs/partie3.4-zookeeper.md`, `scripts/compare.ps1`).
- [x] **Partie 4** : stratégie de tests (`docs/partie4-tests.md`), `scripts/verif-tests.ps1`.
- [ ] **Partie 5** : `graph/MasterService` + `graph/DegreeWorker` (+ accessibilité).
- [ ] **Partie 6** : Kafka, k8s, CI/CD complète, supervision.
- [ ] **Rapport** : `docs/rapport.md`.

## Endpoints

| Service | Méthode | Chemin |
|---|---|---|
| monitor | POST/GET/DELETE | `/api/events` |
| monitor | GET | `/api/history`, `/api/states`, `/api/latest` |
| monitor | GET | `/api/violations` (analyse des traces), `/api/stats` (repas, attente), `/api/handoffs` (ordre causal) |
| supervisor | GET | `/api/forks`, `/api/forks/{id}/available` |
| supervisor | POST | `/api/forks/{id}/acquire?philosopherId=`, `/api/forks/{id}/release?philosopherId=` |
| supervisor | POST | `/api/forks/pair/acquire`, `/api/forks/pair/release` |
| philosopher | GET | `/api/status`, `/api/token/held` |
| philosopher | POST | `/api/start`, `/api/stop`, `/api/token/request`, `/api/token/transfer`, `/api/token/done` |
| philosopher | GET | `/api/token/state` (jetons, files, messages) |
| philosopher | POST | `/api/worker/degree`, `/api/master/degree?nodes=&edges=` |
