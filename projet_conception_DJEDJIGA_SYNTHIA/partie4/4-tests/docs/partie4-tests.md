# Partie 4 – Stratégie de tests

## 1. Principe
Les tests sont rangés dans les quatre catégories du sujet grâce à `@Tag` (JUnit 5), ce qui permet de
lancer chaque catégorie séparément :

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie unit          # ~1 min
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie integration
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie concurrency
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie resilience
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1                         # tout (~4 min)
```
Équivalent Maven : `.\mvnw.cmd test "-Dgroups=unit"` (ou `integration`, `concurrency`, `resilience`).

Trois niveaux d'isolement, du plus rapide au plus réaliste :

| Niveau | Ce qui est réel | Ce qui est simulé | Intérêt |
|---|---|---|---|
| Unitaire | une classe | ses dépendances (Mockito, faux réseau) | rapide, précis, chaque règle isolément |
| Simulation | N protocoles complets, vrais threads, vraies horloges | le réseau (en mémoire : latence, pertes, doublons) | explorer beaucoup de scénarios et de pannes en quelques secondes |
| Intégration HTTP | applications Spring Boot, Tomcat, JSON, HTTP | rien (sauf pannes injectées) | ce qui tournera vraiment |

## 2. Tests par catégorie

### 4.1 Tests unitaires (JUnit 5 + Mockito) — `@Tag("unit")`

| Classe | Ce qui est testé | Outils |
|---|---|---|
| `LamportClockTest` | règles tick / réception, 8 threads × 10 000 ticks sans perte | JUnit |
| `EventStoreTest`, `TraceAnalyzerTest` | historique trié par Lamport, chevauchements, attente, passages causaux | JUnit |
| `EventControllerTest` | API du moniteur : JSON → événement, historique, violations, 400 sur événement invalide | **MockMvc** |
| `NaiveForkTableTest`, `NaivePairTest`, `LockedForkTableTest` | attribution / libération des fourchettes, tout ou rien, failles, corrections | JUnit |
| `ForkControllerTest` | API du superviseur : attribution, refus, paire en JSON, **400** (fourchette inconnue, paramètre manquant), **501** | **MockMvc + Mockito** |
| `SupervisorOneByOneStrategyTest`, `SupervisorPairStrategyTest` | ordre des demandes, nouvelles tentatives, libération | **Mockito** / faux client |
| `TokenProtocolServiceTest` (18) | **demandes horodatées** (diffusion, rediffusion, horloge), **gestion des jetons** (don, garde, cession, priorité, égalité), **doublons**, **erreurs** (mauvais destinataire, transfert échoué), DONE, règle d'attribution | JUnit + faux réseau |
| `TokenProtocolMockitoTest` (7) | mêmes règles, réseau **mocké** : contenu et destinataires des messages, renvoi jusqu'à acquittement, exception réseau | **Mockito** (`verify`, `timeout`, `after`, `argThat`) |
| `TokenControllerTest` | API du philosophe : JSON → protocole, 202, doublon acquitté, **400** (mauvais destinataire, JSON invalide) | **MockMvc + Mockito** |

### 4.2 Tests d'intégration (outils Spring Boot) — `@Tag("integration")`

| Classe | Ce qui est testé |
|---|---|
| `PhilosopherApplicationTests` | `@SpringBootTest` : le contexte Spring démarre |
| `PhilosopherHttpApiTest` | `@SpringBootTest(RANDOM_PORT)` + `@DynamicPropertySource` : un philosophe réel (Tomcat) reçoit une demande en HTTP et **transfère son jeton en HTTP** à un faux pair ; 400 sur message invalide |
| `MultiPhilosopherHttpTest` | **4 applications Spring Boot** en mode TOKEN : diffusion des demandes, transfert des jetons, coordination ; analyse exacte des chevauchements |
| `TokenProtocolSimulationTest` | 5 à 8 protocoles complets sur réseau simulé |
| `ZookeeperStrategyTest` | 5 philosophes contre un **vrai serveur ZooKeeper** embarqué (Curator `TestingServer`) |

### 4.3 Tests de concurrence — `@Tag("concurrency")`

| Classe | Scénario | Résultat attendu |
|---|---|---|
| `NaiveForkTableTest.sameForkGrantedToSeveralPhilosophers` | 10 threads demandent F0 en même temps (naïf) | faille : accordée plusieurs fois |
| `NaivePairTest$Race` | P0 (F0+F1) et P1 (F1+F2) simultanés (naïf) | faille : F1 accordée deux fois |
| `LockedForkTableTest$NoRace` | mêmes scénarios + stress 5 × 300 repas, avec verrou | 0 violation ; **témoin** naïf > 0 |
| `SupervisorHttpConcurrencyTest` | **vrai superviseur Tomcat**, 5 clients HTTP simultanés | LOCKED : 0 violation ; **témoin** NAIVE > 0 |
| `TokenProtocolSimulationTest$Reliable`, `$Fairness` | faim permanente, demandes simultanées, 8 philosophes, équité | 0 violation, tout termine, écart de repas faible |

### 4.4 Tests de résilience — `@Tag("resilience")`

| Classe | Panne simulée | Niveau |
|---|---|---|
| `TokenProtocolSimulationTest$Faulty` | 20 % de messages perdus ; 30 % d'**acquittements perdus** (doublons) ; réseau lent 0–25 ms ; philosophe injoignable 1 s | simulation |
| `ResilienceHttpTest.slowPhilosopher` | un philosophe répond en 150 ms (`philosopher.fault.delay-ms`) | **HTTP réel** |
| `ResilienceHttpTest.lostMessagesEverywhere` | 20 % des messages du protocole perdus chez tous (`philosopher.fault.drop-rate`, réponse 503) | **HTTP réel** |
| `ResilienceHttpTest.crashedPhilosopherNeverBreaksMutualExclusion` | un philosophe s'arrête en plein fonctionnement | **HTTP réel** |
| `ZookeeperStrategyTest.crashedPhilosopherReleasesItsLocks` | panne d'un client ZooKeeper qui détient ses verrous | ZooKeeper réel |

L'injection de pannes en HTTP est faite par `FaultInjectionFilter` (philosopher-service), désactivé par
défaut, activable aussi pour une démo : `$env:FAULT_DELAY_MS=150` ou `$env:FAULT_DROP_RATE=0.2` avant
`run-local.ps1`.

## 3. Résultats

Exécutés pendant le développement (services et applications Spring Boot réels pour les tests HTTP) :

| Test | Résultat |
|---|---|
| Unitaires exécutés (horloge, moniteur, superviseur, protocole) | tous verts |
| `TokenProtocolSimulationTest` (9 scénarios, répétés 5 fois) | 45 / 45, **0 violation** |
| `MultiPhilosopherHttpTest` | repas 83 / 84 / 83 / 86 en 8 s, **0 violation** |
| `SupervisorHttpConcurrencyTest` | LOCKED **0** violation ; témoin NAIVE **33** violations |
| `ResilienceHttpTest` — P2 lent (150 ms) | repas 36 / 35 / 34 / 40, **0 violation** |
| `ResilienceHttpTest` — 20 % de pertes | repas 29 / 25 / 29 / 26, **0 violation** |
| `ResilienceHttpTest` — P2 arrêté après 4 s | avant : 38 / 38 / 37 / 38 ; 4 s après : 39 / 39 / 37 / 39 ; **0 violation** |
| Simulation — 30 % d'acquittements perdus | 970 doublons de messages ignorés, **0 violation** |

Lecture : dans **toutes** les pannes testées, la **sûreté** (exclusion mutuelle) tient. La **vivacité**
tient tant que les pannes sont temporaires (lenteur, pertes, indisponibilité de 1 s) ; après un arrêt
**définitif**, les survivants ne mangent plus qu'une fois puis se bloquent (jetons perdus), ce qui est la
limite connue du protocole par jetons et l'avantage de ZooKeeper (verrous libérés par l'expiration de la
session, testé par `crashedPhilosopherReleasesItsLocks`).

*À compléter après exécution chez soi* : `ForkControllerTest`, `TokenControllerTest`,
`EventControllerTest`, `PhilosopherHttpApiTest`, `TokenProtocolMockitoTest`,
`SupervisorOneByOneStrategyTest`, `ZookeeperStrategyTest` (sortie de `verif-tests.ps1`).

## 4. Propriétés vérifiées par les tests / nécessitant une vérification formelle

| Propriété | Ce que les tests montrent | Ce qu'il faudrait pour la **prouver** |
|---|---|---|
| Exclusion mutuelle (une fourchette, un seul mangeur) | aucune violation sur des milliers de repas, avec pertes, doublons, lenteurs, pannes | explorer **tous** les entrelacements : modèle TLA+ du protocole + vérification par TLC (*model checking*) sur N petit, ou preuve d'invariant |
| Absence d'interblocage | toutes les exécutions testées terminent | preuve que la plus ancienne demande est toujours servie (argument du §6 de `protocole-jetons.md`), vérifiée formellement |
| Absence de famine / équité | écarts de repas faibles, attente max bornée **dans les runs observés** | propriété de **vivacité** (« toute demande finit par être servie ») : vérifiable en TLA+ avec hypothèses d'équité, pas par un test fini |
| Unicité du jeton malgré les doublons | doublons ignorés (seq) dans les scénarios testés | invariant « au plus un détenteur par jeton » prouvé sur le modèle |
| Comportement des API (codes HTTP, JSON) | entièrement vérifié par les tests | — |

Pourquoi les tests ne suffisent pas : un test exécute **quelques** ordonnancements parmi un nombre
exponentiel ; une course qui n'arrive qu'une fois sur un million passe inaperçue (cf. 3.1 : 0 violation
sans pause artificielle alors que la faille existe). Les tests montrent la **présence** de bugs, pas leur
absence (Dijkstra).

## 5. Limites de la stratégie de tests
- **Non-déterminisme** : les tests de concurrence dépendent de l'ordonnanceur ; ils utilisent des pauses
  artificielles (`race-delay-ms`) et des **tests témoins** (le même test doit échouer sur la version
  naïve) pour prouver qu'ils sont capables de détecter le problème.
- **Une seule machine** : l'analyse des chevauchements utilise l'heure physique, exacte sur une machine,
  approximative sur plusieurs (dérive d'horloges).
- **Pannes réseau partielles** : les pannes injectées sont des pertes / délais côté réception ; les
  partitions réseau réelles (asymétriques, de longue durée) ne sont pas testées.
- **Panne définitive** : seule la sûreté est vérifiée ; la reprise (régénération de jeton) n'est pas
  implémentée.
- **Durée** : quelques secondes par scénario ; une famine rare sur de longues durées ne serait pas vue.
- **Taille** : 4 à 8 philosophes ; le passage à l'échelle n'est pas testé.
