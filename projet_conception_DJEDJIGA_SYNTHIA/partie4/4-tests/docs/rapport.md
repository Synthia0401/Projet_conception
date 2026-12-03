# Rapport technique – Dîner des philosophes en microservices

## 1. Architecture générale
<!-- schéma des services, ports, flux HTTP -->

## 2. Philosophes gâtés (partie 1)
- Horloges logiques : règles utilisées
- Reconstruction de l'historique par le moniteur

## 3. Supervision naïve (partie 2)
Voir `partie2-failles.md` (implémentation, 7 failles, tests associés, démos).
<!-- Ajouter : captures du tableau de bord (interblocage, violation), extrait de /api/forks, logs -->

## 4. Section critique (partie 3.1 / 3.2)
- Mise en évidence de la race condition
- Choix du verrou et justification

## 5. Protocole distribué par jetons (partie 3.3)
Voir `protocole-jetons.md`.

## 6. Comparaison avec ZooKeeper (partie 3.4)
| Critère | Protocole par jetons | ZooKeeper |
|---|---|---|
| Nb de messages par repas | | |
| Tolérance aux pannes | | |
| Complexité | | |
| Point unique de défaillance | | |

## 7. Stratégie de tests (partie 4)
- Propriétés vérifiées par les tests / propriétés nécessitant une vérification formelle
- Limites

## 8. Master–Worker (partie 5)
- Partitionnement, doubles comptages, relance des tâches
- Mesures de performance (nb Workers × taille du graphe)
- Accessibilité

## 9. DevOps (partie 6)

## 10. Difficultés rencontrées et solutions
