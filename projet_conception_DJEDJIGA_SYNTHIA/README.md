# Partie 3 – Exclusion mutuelle : quatre versions

Chaque dossier est **un projet complet et autonome** (même structure que le projet des parties 1 et 2),
qui ajoute une sous-partie à la précédente. On peut ouvrir, compiler et lancer chaque dossier seul.

| Dossier | Sous-partie | Ce que la version ajoute | Doc principale |
|---|---|---|---|
| `3.1-paire-sans-verrou/` | 3.1 | demande des **deux fourchettes en une requête** (tout ou rien) → plus d'interblocage ; **course critique** démontrée ; analyse exacte des traces dans le moniteur | `docs/partie3.1-paire-sans-verrou.md` |
| `3.2-paire-avec-verrou/` | 3.2 | **section critique** (`ReentrantLock`) dans le superviseur → 0 violation ; failles de la partie 2 corrigées ; limite d'équité mesurée | `docs/partie3.2-paire-avec-verrou.md` |
| `3.3-jetons/` | 3.3 | **plus de superviseur** : protocole par jetons, file ordonnée par horloges de Lamport, retransmission, transferts sans duplication, règle « deux fourchettes quelconques » | `docs/protocole-jetons.md` + `docs/partie3.3-jetons.md` |
| `3.4-zookeeper/` | 3.4 | verrous distribués **ZooKeeper** (Apache Curator), ZooKeeper embarqué (sans Docker), **comparaison** des solutions | `docs/partie3.4-zookeeper.md` |

## Lancer une version (PowerShell, depuis le dossier de la version)
```powershell
cd 3.3-jetons
.\mvnw.cmd clean package
.\scripts\run-local.ps1 -Mode TOKEN
# tableau de bord : http://localhost:8080 (cocher « Contrôles »)
irm http://localhost:8080/api/violations | Measure-Object     # analyse exacte : chevauchements de repas
irm http://localhost:8080/api/stats                             # repas et temps d'attente par philosophe
.\scripts\stop-local.ps1
```

| Version | Commande de démo |
|---|---|
| 3.1 | `.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race` (violations) · `-Demo Deadlock` (plus d'interblocage) |
| 3.2 | `.\scripts\run-local.ps1 -Mode SUPERVISOR_PAIR -Demo Race` (0 violation) · `-SupervisorMode NAIVE` pour comparer |
| 3.3 | `.\scripts\run-local.ps1 -Mode TOKEN` · `-ForkRule RANDOM` · `.\scripts\token-state.ps1` |
| 3.4 | `.\scripts\run-local.ps1 -Mode ZOOKEEPER` · `.\scripts\compare.ps1` (tableau comparatif) |

Si PowerShell refuse les scripts : `powershell -ExecutionPolicy Bypass -File .\scripts\run-local.ps1 ...`
Pense à couper l'Auto Build de VS Code avant `mvnw clean` (Ctrl+Shift+P → *Java: Toggle Auto Build*).

## Résultats clés (mesurés pendant le développement)

| | 3.1 sans verrou | 3.2 avec verrou | 3.3 jetons | 3.4 ZooKeeper |
|---|---|---|---|---|
| Interblocage | non | non | non | non (ordre global des verrous) |
| Violations, démo Race (pause 200 ms) | **152** | **0** | — (pas de superviseur) | — |
| Violations, fonctionnement normal | 0 (course rare mais possible) | 0 | 0 | 0 attendu (`ZookeeperStrategyTest`) |
| Équité (repas P0…P4, mêmes conditions) | inégale | 59/49/49/48/43 | **50/51/51/52/51** | FIFO par fourchette |
| Panne d'un philosophe | superviseur intact | superviseur intact | **blocage en cascade**, 0 violation | verrous libérés à l'expiration de la session |
| Point unique de défaillance | superviseur | superviseur | aucun | ZooKeeper (→ cluster) |
| Horloges de Lamport = ordre réel des passages de fourchette (`/api/handoffs`) | non garanti | **66 / 155** | **181 / 181** | — |

## Ce qui a été vérifié et comment
- Les 4 versions ont été **compilées contre Spring Boot 4.1.2** et les services **lancés pour de vrai**
  (moniteur, superviseur, 5 philosophes en HTTP) ; les chiffres ci-dessus viennent de ces exécutions.
- Tests exécutés : `LamportClockTest`, `EventStoreTest`, `TraceAnalyzerTest`, `NaiveForkTableTest`,
  `NaivePairTest`, `LockedForkTableTest`, `SupervisorPairStrategyTest`, `TokenProtocolServiceTest` (18),
  `TokenProtocolSimulationTest` (9 scénarios, répétés 5 fois : 45/45), `MultiPhilosopherHttpTest`
  (4 applications Spring Boot réelles).
- **Non exécutés de mon côté** (dépendances indisponibles dans mon environnement, à lancer avec
  `.\mvnw.cmd clean test`) : les tests Mockito (`SupervisorOneByOneStrategyTest`, `TokenProtocolMockitoTest`),
  `PhilosopherApplicationTests`, et **tout ce qui utilise ZooKeeper/Curator** (`ZookeeperStrategyTest`,
  le mode ZOOKEEPER, `compare.ps1`). Le code ZooKeeper est écrit avec l'API Curator 5 et vérifié à la
  compilation seulement : c'est la première chose à tester sur ta machine.

## Correspondance avec le sujet (partie 3)

| Exigence du sujet | Où |
|---|---|
| 3.1 – demande des deux fourchettes en même temps ; atomicité non garantie | `NaiveForkTable.acquirePair`, `SupervisorPairStrategy`, `NaivePairTest$Race`, démo `-Demo Race` |
| 3.2 – vérifier F_i et F_i+1, réserver les deux ou refuser, sous verrou | `LockedForkTable.acquirePair`, `LockedForkTableTest` |
| 3.3 – N microservices, deux fourchettes quelconques, P_i gère F_i, pas de service de fourchettes | `ForkAssignment` (NEIGHBORS / RANDOM), jeton F_i initial chez P_i, pas de superviseur en mode TOKEN |
| jeton unique qui circule ; diffusion de demandes (id + horodatage logique) ; mémorisation | `TokenProtocolService` (REQUEST, TOKEN, files triées par Lamport) |
| concevoir le protocole | `docs/protocole-jetons.md` |
| règle d'attribution automatique | `ForkAssignment`, §2 de la conception |
| demandes simultanées, délais, retransmission | rediffusion des demandes, renvoi des jetons, `seq` anti-doublon ; simulation avec pertes |
| une fourchette jamais utilisée simultanément | §6 de la conception ; `/api/violations` = 0 ; tests de simulation et HTTP |
| équité | priorité (horodatage, id) ; mesures : 50–52 repas chacun |
| interblocage et famine : étudier, proposer, implémenter | §6 de la conception (arguments) + règle de cession |
| tester avec demandes simultanées, analyser les traces | `TokenProtocolSimulationTest`, `MultiPhilosopherHttpTest`, trace réelle annotée et `/api/handoffs` dans `docs/partie3.3-jetons.md` |
| contraintes : Spring Boot, HTTP, pas de superviseur, correct en concurrence | `philosopher-service`, `HttpTokenNetwork`, état sous `synchronized`, aucun envoi sous verrou |
| 3.4 – seconde solution ZooKeeper (verrouillage distribué) + comparaison | `ZookeeperStrategy`, `zookeeper-server`, `docs/partie3.4-zookeeper.md`, `scripts/compare.ps1` |
