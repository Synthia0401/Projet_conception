# Conception du protocole par jetons (partie 3.3)

## Hypothèses
- N philosophes, P_i gère F_i et détient au départ le jeton de F_i.
- Messages HTTP, pouvant être retardés / perdus (à préciser).

## Règle d'attribution des deux fourchettes
<!-- TODO -->

## Messages
| Message | Émetteur → Destinataire | Contenu | Endpoint |
|---|---|---|---|
| REQUEST | demandeur → tous | id, horodatage, fourchettes | POST /api/token/request |
| TOKEN | détenteur → demandeur | forkId, from, to, horodatage | POST /api/token/transfer |

## Règles de réception
<!-- Que fait P_j quand il reçoit une demande ? selon qu'il pense / a faim / mange -->

## Sûreté (exclusion mutuelle)
<!-- Pourquoi une fourchette ne peut pas être utilisée par 2 philosophes -->

## Vivacité : interblocage et famine
<!-- Argument + mécanisme -->

## Pannes, délais, retransmission
