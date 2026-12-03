# Partie 4 – Tests unitaires et tests d'intégration

`4-tests/` est le projet complet (parties 1 à 3.4) avec la stratégie de tests de la partie 4.

## Vérifier en 2 commandes (PowerShell, dans le dossier 4-tests)
```powershell
cd 4-tests
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1 -Categorie unit        # ~1-2 min la 1re fois
powershell -ExecutionPolicy Bypass -File .\scripts\verif-tests.ps1                       # tout (~4 min)
```
Catégories : `unit`, `integration`, `concurrency`, `resilience`. Résultat : une ligne `[OK]`/`[KO]` par
classe de test, puis `=== ... : OK`.

## Ce qui a été ajouté par rapport à la 3.4
| Sujet 4.x | Ajout |
|---|---|
| 4.1 unitaires JUnit 5 + Mockito | `TokenControllerTest`, `ForkControllerTest`, `EventControllerTest` (MockMvc + Mockito : JSON, codes 202/400/501) |
| 4.2 intégration, outils Spring Boot | `PhilosopherHttpApiTest` (`@SpringBootTest(RANDOM_PORT)` + `@DynamicPropertySource`), `HttpCluster` (N applications Spring Boot) |
| 4.3 concurrence | `SupervisorHttpConcurrencyTest` : vrai superviseur Tomcat, 5 clients HTTP simultanés, avec témoin |
| 4.4 résilience | `ResilienceHttpTest` (lenteur, 20 % de pertes, arrêt d'un philosophe, en vrai HTTP) + `FaultInjectionFilter` |
| 4.5 analyse | `docs/partie4-tests.md` : tableau complet, résultats, tests vs vérification formelle, limites |
| organisation | tous les tests tagués `@Tag("unit" / "integration" / "concurrency" / "resilience")` |

Exécutés de mon côté : 78 tests (dont les tests HTTP réels de concurrence et de résilience), 0 échec.
Écrits mais exécutés seulement chez toi : les tests MockMvc, `@SpringBootTest`, Mockito et ZooKeeper.
