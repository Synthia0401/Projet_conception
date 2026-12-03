# Partie 3.4 – Verrous distribués avec ZooKeeper, et comparaison

## ZooKeeper en deux mots
Apache ZooKeeper est un service de coordination : un petit arbre de nœuds (*znodes*), répliqué et
fortement cohérent, auquel tous les microservices se connectent. Trois mécanismes suffisent à faire un verrou :

| Mécanisme | Rôle dans le verrou |
|---|---|
| nœud **séquentiel** | ZooKeeper numérote les nœuds créés (`lock-0000000007`) : le plus petit numéro détient le verrou, les autres font la queue → **FIFO, équitable** |
| nœud **éphémère** | supprimé automatiquement quand la session du client se termine → un philosophe mort **libère ses verrous** |
| **watch** | chaque attente surveille le nœud juste devant elle et est prévenue quand il disparaît → **pas d'attente active** |

On n'écrit pas ce protocole à la main : la bibliothèque **Apache Curator** fournit la recette
`InterProcessMutex` (un verrou) et `InterProcessMultiLock` (plusieurs verrous pris comme un seul).

## Implémentation : `ZookeeperStrategy`
- un verrou par fourchette : `/philosophes/forks/F<k>` ;
- **même règle d'attribution qu'en 3.3** (`FORK_RULE` = NEIGHBORS / RANDOM) → comparaison à l'identique ;
- `acquireForks()` : `new InterProcessMultiLock(client, [F_a, F_b]).acquire()` ;
- `releaseForks()` : `release()` ;
- **pas d'interblocage** : `InterProcessMultiLock` prend les verrous dans l'ordre de la liste, et la règle
  renvoie toujours les fourchettes **triées** → tout le monde verrouille dans le même ordre global
  (ordonnancement des ressources : la condition d'attente circulaire de Coffman est impossible) ;
- session ZooKeeper de 15 s ; un écouteur signale SUSPENDED / LOST (voir limites).

Le superviseur n'est pas utilisé. Les philosophes **ne se parlent plus** : ZooKeeper arbitre.

## Lancer
```powershell
.\mvnw.cmd clean package                    # construit aussi zookeeper-server (ZooKeeper embarqué)
.\scripts\run-local.ps1 -Mode ZOOKEEPER     # démarre ZooKeeper embarqué + moniteur + 5 philosophes
irm http://localhost:8080/api/violations | Measure-Object
irm http://localhost:8080/api/stats
.\scripts\stop-local.ps1
```
- ZooKeeper embarqué = module `zookeeper-server` (Curator `TestingServer`, port 2181) : **pas besoin de
  Docker** ni d'installer ZooKeeper. Avec un vrai serveur : `-ZkConnect hote:2181 -NoEmbeddedZk`.
- Docker : `docker compose up --build` (image officielle `zookeeper:3.9`, philosophes en mode ZOOKEEPER).

**Démo de panne** (l'avantage décisif sur les jetons) : pendant que ça tourne, tuer un philosophe
(`Stop-Process -Id <pid>` d'un philosophe, PID dans `logs\pids.txt`) → après expiration de sa session
(≤ 15 s), ses verrous disparaissent et les autres continuent de manger. En 3.3, la même panne bloquait
tout le système.

## Tests (`ZookeeperStrategyTest`, vrai ZooKeeper embarqué, sans Docker)
| Test | Vérifie |
|---|---|
| `fivePhilosophersNeighbours` | 5 × 30 repas, 0 violation, tout termine |
| `randomForksAnyPair` | idem avec deux fourchettes quelconques (ordre global des verrous) |
| `crashedPhilosopherReleasesItsLocks` | P0 meurt en tenant F0+F1 (session fermée sans `release`) → P1 obtient F1 |

```powershell
.\mvnw.cmd -pl philosopher-service -am test "-Dtest=ZookeeperStrategyTest" "-Dsurefire.failIfNoSpecifiedTests=false"
```

## Comparaison

### Mesures
`.\scripts\compare.ps1` lance successivement superviseur + verrou (3.2), jetons (3.3) et ZooKeeper (3.4)
dans les mêmes conditions et écrit le tableau dans `docs\resultats-comparaison.md`
(violations, repas par philosophe, attente moyenne et maximale, messages par repas).

Mesures déjà faites pendant le développement (5 philosophes, services réels, réflexion 0–100 ms,
repas 100–300 ms, 30 s) :

| | Violations | Repas P0…P4 | Attente moy. | Messages / repas |
|---|---|---|---|---|
| 3.2 superviseur + verrou | 0 | 59 / 49 / 49 / 48 / 43 | 286–476 ms | 2 par repas + 1 par **tentative refusée** (attente active) |
| 3.3 jetons | 0 | 50 / 51 / 51 / 52 / 51 | ≈ 350 ms | ≈ 10 (simulation : 10,4) |
| 3.4 ZooKeeper | à mesurer avec `compare.ps1` | | | ≈ 4 opérations ZooKeeper par verrou (création, lecture des fils, watch, suppression) |

### Analyse

| Critère | 3.3 Protocole par jetons | 3.4 ZooKeeper |
|---|---|---|
| Sûreté | jeton unique + numéros de séquence (doublons ignorés) | nœuds séquentiels dans un service **linéarisable** |
| Interblocage | évité par la priorité de Lamport (le plus ancien gagne) | évité par l'**ordre global** des verrous |
| Équité | ordre des horodatages de Lamport | FIFO par fourchette (numéros séquentiels) |
| Attente | `wait/notifyAll`, rediffusion périodique | watch : réveil par notification |
| Messages | O(N) par repas (diffusion à tous) | O(1) par verrou, indépendant de N |
| **Panne d'un philosophe** | **jeton perdu → blocage en cascade** (mesuré) | **nœud éphémère supprimé → verrou libéré** après la session |
| Point unique de défaillance | aucun | le service ZooKeeper (→ cluster de 3 ou 5 serveurs, quorum majoritaire) |
| Partition réseau | un philosophe isolé garde ses jetons | un client isolé perd sa session : son verrou peut être donné à un autre **alors qu'il croit encore le détenir** (il doit arrêter de manger sur SUSPENDED/LOST, ou utiliser des jetons de clôture / *fencing tokens*) |
| Infrastructure | aucune | un cluster ZooKeeper à déployer et surveiller |
| Code à écrire et à prouver | élevé (~400 lignes, protocole maison) | faible (~60 lignes, recette éprouvée) |
| Connaissance des pairs | chaque philosophe doit connaître tous les autres | chacun ne connaît que ZooKeeper |
| Horloges de Lamport = ordre réel des passages de fourchette (`/api/handoffs`) | **181 / 181** passages causaux | **36 / 71** seulement (mesuré) : les philosophes n'échangent aucun message, leurs horloges ne se synchronisent pas |

**Conclusion** : le protocole par jetons montre qu'on peut se passer de tout coordinateur, mais toute la
difficulté (pertes, doublons, ordre, pannes) retombe sur notre code, et la panne définitive d'un
participant reste non résolue. ZooKeeper déplace cette difficulté dans un composant spécialisé et éprouvé,
qui gère en plus la panne des clients ; le prix est une dépendance d'infrastructure (à rendre elle-même
tolérante aux pannes en cluster) et une attention particulière aux pertes de session.
