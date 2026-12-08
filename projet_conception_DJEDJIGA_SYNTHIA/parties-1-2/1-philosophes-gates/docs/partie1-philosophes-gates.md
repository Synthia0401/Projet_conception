# Partie 1 – Philosophes gâtés

## Ce que demande le sujet
- N instances indépendantes de `philosopher-service`, durées de réflexion et de repas aléatoires.
- Aucune ressource partagée : les philosophes peuvent manger en même temps.
- Un `monitor-service` reçoit `HUNGRY`, `EATING`, `DONE`, chacun avec une horloge logique locale,
  reconstruit l'historique et fournit un tableau de bord.

## Implémentation

| Élément | Où | Rôle |
|---|---|---|
| Boucle de vie | `philosopher-service/.../core/Philosopher.java` | Penser → Avoir faim → Manger → Penser, durées tirées au hasard (`think-*-ms`, `eat-*-ms`) |
| Stratégie | `strategy/SpoiledStrategy.java` | `acquireForks()` ne fait rien : chacun a ses couverts |
| Horloge | `common/.../clock/LamportClock.java` | `tick()` : H = H + 1 avant chaque événement ; `onReceive(T)` : H = max(H, T) + 1 (utilisée à partir de la partie 3) |
| Envoi | `client/MonitorClient.java` | `POST /api/events` vers le moniteur, avec timeout ; si le moniteur est absent, le philosophe continue |
| Moniteur | `monitor-service/.../EventStore.java` | stocke les événements, historique trié par (horloge, id) = ordre total de Lamport |
| Tableau de bord | `monitor-service/.../static/index.html` | état courant de chaque philosophe, rafraîchi automatiquement |

Le philosophe délègue l'obtention des fourchettes à une `ForkStrategy` : la boucle reste la même
dans toutes les versions, seule la stratégie change (partie 2 : `SupervisorOneByOneStrategy`).

## Pourquoi une horloge logique
Les horloges physiques des machines ne sont pas synchronisées et les messages arrivent au moniteur
dans le désordre. L'horloge de Lamport garantit que si un événement a précède causalement b,
alors H(a) < H(b). Trier par (H, id) donne un ordre total cohérent avec la causalité.

## Résultat attendu
Tout le monde mange, aucune attente (les fourchettes ne sont pas partagées), et pour chaque
philosophe les horloges des événements se suivent : 1, 2, 3, …
