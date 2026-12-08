# Partie 2 – Supervision naïve : implémentation et failles

## Implémentation

**Superviseur** (`supervisor-service`, `NaiveForkTable`) : un tableau `owner[f]` (-1 = libre).

| Endpoint | Rôle |
|---|---|
| `GET /api/forks/{f}/available` | la fourchette est-elle libre ? |
| `POST /api/forks/{f}/acquire?philosopherId=p` | l'attribuer si libre (sinon `granted=false`) |
| `POST /api/forks/{f}/release?philosopherId=p` | accepter sa libération |

Conformément au sujet, il ne fait **aucun contrôle global** : il ne sait pas qui doit utiliser
quelle fourchette, ne vérifie pas qu'un philosophe a déjà l'autre, ni que celui qui libère est
le détenteur. Le code n'est pas synchronisé.

**Philosophe** (`SupervisorOneByOneStrategy`) : Pᵢ utilise Fᵢ (gauche) et F₍ᵢ₊₁₎ mod N (droite).
Pour chaque fourchette, gauche puis droite :
`available ?` → si oui `acquire` → si refusé ou non disponible, attendre `retry-ms` et recommencer.
Il garde la gauche pendant qu'il attend la droite, sans limite de temps.

## Failles recensées

Tests : `supervisor-service/.../NaiveForkTableTest` (classe `Failles`) et
`philosopher-service/.../SupervisorOneByOneStrategyTest`. Chaque test **passe quand la faille existe**.

| # | Faille | Propriété violée | Scénario / test |
|---|---|---|---|
| 1 | *Check-then-act* non atomique dans `acquire` : plusieurs threads Tomcat lisent « libre » avant que l'un écrive « prise » | Exclusion mutuelle | 10 threads demandent F0 en même temps → accordée **10 fois** (`sameForkGrantedToSeveralPhilosophers`) |
| 2 | Chacun prend sa gauche puis attend sa droite | Absence d'interblocage | les 5 ont leur gauche, plus aucune fourchette libre, attente circulaire P0→P1→…→P4→P0 (`everyoneTakesLeftForkThenNobodyCanEat`, `keepsWaitingForeverIfRightForkNeverFrees`) |
| 3 | Libération sans vérifier le détenteur | Exclusion mutuelle | P3 libère F0 de P0, P1 la prend pendant que P0 mange (`forkCanBeReleasedByWrongPhilosopher`) |
| 4 | Aucun contrôle de qui demande quoi | Cohérence / équité | P0 accapare les 5 fourchettes (`philosopherCanTakeForksThatAreNotHis`) |
| 5 | `available` et `acquire` sont deux requêtes HTTP séparées | Réponse périmée (TOCTOU) | « libre » puis refus ; aller-retour inutile, et combiné à 1 ce n'est pas toujours rattrapé (`availabilityAnswerCanBeOutdated`) |
| 6 | Aucune file d'attente des demandes | Équité → famine possible | P0 rend puis reprend F1 100 fois devant P1 qui attend (`noQueueSoWaitingPhilosopherCanBeOvertaken`) |
| 7 | Attente active (polling toutes les `retry-ms`) | Performance | charge réseau et CPU proportionnelle au temps d'attente (visible dans les logs « attend F… depuis N tentatives ») |

## Reproduire en direct

```powershell
.\scripts\run-local.ps1 -Demo Deadlock   # faille 2
.\scripts\run-local.ps1 -Demo Race       # faille 1
.\scripts\stop-local.ps1
```

Sur http://localhost:8080, cocher **Contrôles** : le tableau de bord signale
- « Exclusion mutuelle violée » quand deux voisins sont `EATING` en même temps ;
- « Interblocage probable » quand tous sont `HUNGRY` sans nouvel événement depuis 3 s.

`http://localhost:8081/api/forks` montre alors l'état des fourchettes (en interblocage : F*i* → P*i* pour tout *i*).

| Démo | Réglages | Pourquoi ça déclenche la faille |
|---|---|---|
| Deadlock | réflexion 0–50 ms, repas 50–100 ms, 300 ms entre les deux fourchettes | tout le monde a faim quasi en même temps et a pris sa gauche avant que quiconque demande sa droite |
| Race | pause de 200 ms dans le superviseur entre lecture et écriture | deux voisins demandant la fourchette commune dans la même fenêtre l'obtiennent tous les deux |

Sans ces réglages, les failles existent toujours mais apparaissent rarement : c'est ce qui les
rend dangereuses (un test « ça marche » ne prouve rien en concurrence).

## Limites des tests

- Les tests de concurrence montrent qu'une faille **existe** ; ils ne peuvent pas prouver qu'une
  version corrigée n'en a **aucune** (il faudrait explorer tous les entrelacements : vérification formelle).
- Le moniteur voit les événements avec un retard réseau ; l'analyse exacte (`/api/violations`) compare les intervalles [EATING, DONE] de chaque fourchette.

## Ce qui en découle pour la partie 3

- Faille 1 → section critique autour de « vérifier + réserver » (3.2).
- Faille 2 → demander les **deux** fourchettes en une seule opération atomique (3.1/3.2), ou ordonner les ressources.
- Failles 3/4 → vérifier le détenteur et les fourchettes autorisées.
- Faille 6 → file d'attente ordonnée (horodatage logique) dans le protocole par jetons (3.3).
