# Partie 3.3 – Protocole distribué par jetons : tests et résultats

La conception (règles, messages, argument de correction, limites) est dans **`protocole-jetons.md`**.

## Lancer
```powershell
.\mvnw.cmd clean package
.\scripts\run-local.ps1 -Mode TOKEN                    # fourchettes voisines
.\scripts\run-local.ps1 -Mode TOKEN -ForkRule RANDOM   # deux fourchettes quelconques
.\scripts\token-state.ps1                               # jetons, files, messages de chaque philosophe
irm http://localhost:8080/api/violations | Measure-Object
irm http://localhost:8080/api/stats
.\scripts\stop-local.ps1
```
Aucun superviseur n'est démarré en mode TOKEN. Endpoints utiles d'un philosophe :
`GET /api/token/state` (jetons, transferts en cours, files de demandes, compteurs de messages),
`GET /api/token/held`, `GET /api/status`.

Les logs de chaque philosophe racontent le protocole (voir l'analyse d'une trace réelle plus bas).

## Tests

| Fichier | Type | Ce qui est vérifié |
|---|---|---|
| `TokenProtocolMockitoTest` | unitaire **JUnit 5 + Mockito** (7 tests) | réseau mocké : diffusion à chacun des 4 autres (jamais à soi), contenu du transfert (de, vers, seq), aucun envoi pour une fourchette non demandée, **renvoi jusqu'à acquittement** puis arrêt, exception réseau traitée comme un échec, jeton gardé contre une demande plus récente, doublon acquitté sans rien renvoyer |
| `TokenProtocolServiceTest` | unitaire (18 tests) | diffusion avec un seul horodatage, rediffusion, horloge à la réception, don quand on pense, garde pendant le repas, garde contre plus récent, **cession à plus ancien**, égalité départagée par l'id, plus ancien servi quel que soit l'ordre d'arrivée, **doublon de jeton ignoré**, transfert renvoyé sans réinstaller le jeton, mauvais destinataire refusé, DONE, demande réordonnée après son DONE, règles d'attribution |
| `TokenProtocolSimulationTest` | intégration en mémoire (9 scénarios) | 5 à 8 philosophes complets + réseau simulé ; sûreté (0 violation), vivacité (tout termine), équité ; pertes, doublons, lenteur, panne temporaire |
| `MultiPhilosopherHttpTest` | intégration HTTP | **4 applications Spring Boot réelles** en mode TOKEN + faux moniteur ; analyse exacte des chevauchements |

Le faux réseau (`SimulatedNetworks.Simulated`) permet de tester le protocole sans HTTP : c'est pour ça que
l'envoi passe par l'interface `TokenNetwork`.

## Résultats (exécutés pendant le développement)

**Simulation** (`TokenProtocolSimulationTest`, 5 exécutions complètes : 45/45 scénarios réussis)

| Scénario | Violations | Repas | Attente max | Messages / repas |
|---|---|---|---|---|
| 5 voisins, 100 repas chacun | 0 | 100 ×5 | 14 ms | 10,4 |
| faim permanente | 0 | 100 ×5 | 9 ms | 10,4 |
| fourchettes quelconques | 0 | 100 ×5 | 21 ms | 10,3 |
| 8 philosophes, fourchettes quelconques | 0 | 60 ×8 | 25 ms | 16,4 |
| 20 % de messages perdus | 0 | 50 ×5 | 170 ms | 9,3 |
| 30 % d'acquittements perdus (970 doublons) | 0 | 50 ×5 | 23 ms | 13,0 |
| réseau lent 0–25 ms | 0 | 20 ×5 | 130 ms | 11,3 |
| P2 injoignable 1 s puis revient | 0 | 40 ×5 | 1014 ms | 11,7 |
| équité : 3 s de faim permanente | 0 | 503/504/499/497/496 | 19 ms | 10,4 |

**HTTP, 4 applications Spring Boot** (`MultiPhilosopherHttpTest`, 8 s) : repas 58/57/57/59, **0 violation**.

**Services réels séparés** (5 philosophes + moniteur, 30 s, analyse `/api/violations`)

| | Violations | Repas P0…P4 | Attente moyenne |
|---|---|---|---|
| TOKEN, voisins | 0 | 50 / 51 / 51 / 52 / 51 (total 255) | ≈ 350 ms |
| TOKEN, fourchettes quelconques | 0 | 38 / 40 / 38 / 37 / 35 | ≈ 570 ms |
| *3.2 superviseur + verrou, mêmes conditions* | *0* | *59 / 49 / 49 / 48 / 43 (total 248)* | *286 à 476 ms selon le philosophe* |

Conditions identiques : réflexion 0–100 ms, repas 100–300 ms, 30 s, fourchettes voisines.
→ même sûreté et même débit que la 3.2, **sans superviseur**, et une **équité** nettement meilleure
(écart de 2 repas au lieu de 16) grâce à la file ordonnée par horloges de Lamport.

**Panne définitive** : `kill -9` de P2 après 10 s → plus aucun repas pendant les 20 s suivantes
(P1 renvoie indéfiniment F2 à P2 ; P3 attend F3 perdu en gardant F4 ; P4 attend F4 en gardant F0 ;
P0 attend F0) — **0 violation**. Limite documentée (§8 de la conception).

## Analyse d'une trace réelle

Extrait **réel** (5 philosophes, logs fusionnés par heure ; services lancés avec
`run-local.ps1 -Mode TOKEN`, réflexion 0–100 ms, repas 100–300 ms). Au démarrage, les cinq ont faim
presque en même temps et leurs demandes portent **toutes l'horodatage 2** : c'est le pire cas de
demandes simultanées.

```
20:33:13.457 P1 a faim : demande F[1, 2] (horloge 2)
20:33:13.526 P0 a faim : demande F[0, 1] (horloge 2)
20:33:13.534 P3 a faim : demande F[3, 4] (horloge 2)
20:33:13.691 P2 a faim : demande F[2, 3] (horloge 2)
20:33:13.691 P4 a faim : demande F[0, 4] (horloge 2)
20:33:13.903 P1 cède le jeton F1 à P0 : sa demande P0@2 est plus ancienne que la mienne P1@2
20:33:13.949 P2 cède le jeton F2 à P1 : sa demande P1@2 est plus ancienne que la mienne P2@2
20:33:14.112 P0 reçoit le jeton F1 de P1 (seq 1)
20:33:14.115 P0 a les jetons F[0, 1] : il mange
20:33:14.132 P4 cède le jeton F4 à P3 : sa demande P3@2 est plus ancienne que la mienne P4@2
20:33:14.180 P3 cède le jeton F3 à P2 : sa demande P2@2 est plus ancienne que la mienne P3@2
20:33:14.333 P0 DONE (horloge=11, fourchettes=[0, 1])
20:33:14.372 P0 donne le jeton F0 à P4 (demande la plus ancienne : P4@2)
20:33:14.384 P0 donne le jeton F1 à P1 (demande la plus ancienne : P1@2)
20:33:14.405 P1 reçoit le jeton F1 de P0 (seq 2)
20:33:14.406 P1 a les jetons F[1, 2] : il mange
20:33:14.407 P1 EATING (horloge=15, fourchettes=[1, 2])
20:33:14.496 P0 a faim : demande F[0, 1] (horloge 16)
20:33:14.744 P1 donne le jeton F1 à P0 (demande la plus ancienne : P0@16)
20:33:14.744 P1 donne le jeton F2 à P2 (demande la plus ancienne : P2@2)
```

Lecture :
1. **Égalité d'horodatage** : les cinq demandes sont à 2. L'ordre total (horodatage, id) départage :
   P0 < P1 < P2 < P3 < P4. Chacun cède son jeton au voisin d'id plus petit (règle 4 : il a faim mais
   n'est pas prioritaire). Aucun cycle : P0, le plus prioritaire, obtient F0 et F1 et mange.
2. **Exclusion mutuelle** : F1 passe de P1 à P0 (seq 1), puis de P0 à P1 (seq 2) : un seul détenteur à
   la fois, la version du jeton augmente à chaque transfert.
3. **Équité** : à la fin de son repas, P0 donne F0 à P4@2 et F1 à P1@2, les demandes les plus anciennes,
   alors qu'il a lui-même de nouveau faim juste après (P0@16) : il ne peut pas reprendre ses jetons
   avant les autres. Ensuite P1 sert P2@2 (plus ancien) et P0@16.
4. **Horloges** : P1 mange à l'horloge 15 après avoir reçu F1 de P0, dont le DONE était à 11.
   La réception du jeton a avancé l'horloge de P1 au-delà de celle de P0.

### Analyse causale de toute la trace : `GET /api/handoffs`
Le moniteur reconstitue chaque **passage de fourchette** (repas de A puis repas de B sur la même fourchette)
et vérifie que horloge(DONE de A) < horloge(EATING de B).

| 20 s, 5 philosophes, mêmes conditions | Passages | Ordre causal respecté | Non respecté |
|---|---|---|---|
| **3.3 jetons** | 181 | **181** | **0** |
| 3.2 superviseur + verrou | 155 | 66 | **89** (ex : P4 DONE@3 puis P0 EATING@2 sur F0) |

Avec les jetons, l'ordre de Lamport reflète **toujours** l'ordre réel d'utilisation d'une fourchette,
car le jeton transporte l'horloge. Avec un superviseur, aucune horloge ne circule entre philosophes :
l'historique ordonné par Lamport peut placer un repas **avant** celui qui l'a précédé en réalité. Les deux
versions respectent l'exclusion mutuelle (0 violation), mais seule la 3.3 a des horloges qui capturent la
causalité.

```powershell
irm http://localhost:8080/api/handoffs     # résumé + exemples
```

## Propriétés vérifiées par les tests / nécessitant une preuve
- vérifié **sur les exécutions testées** : 0 violation, terminaison, équité, robustesse aux pertes et doublons ;
- **non prouvé** : l'absence de violation sur *tous* les entrelacements possibles. Les tests montrent
  l'absence de bug dans les scénarios explorés ; une preuve exigerait une vérification formelle
  (modèle TLA+ / model checking du protocole).

## Différences avec une implémentation « par copie » (5 projets philosophe-1…5)
- un seul `philosopher-service`, configuré par variables d'environnement (id, ports, règle) ;
- une seule horloge de Lamport, partagée par le protocole et les événements du moniteur ;
- transfert de jeton **sans duplication** possible (seq + pas de réinstallation en cas d'échec) ;
- règle d'attribution configurable (« deux fourchettes quelconques ») ;
- aucun envoi réseau sous verrou ; attente sans boucle active (`wait/notifyAll`).
