# Conception du protocole par jetons (partie 3.3)

Code : `philosopher-service/.../token/TokenProtocolService.java` (toute la logique),
`ForkAssignment` (règle d'attribution), `TokenNetwork` / `HttpTokenNetwork` (envoi des messages),
`api/TokenController` (réception).

## 1. Hypothèses
- N philosophes P₀…Pₙ₋₁ et N fourchettes F₀…Fₙ₋₁. Chaque fourchette a **un jeton unique** ;
  au départ Pᵢ détient le jeton de Fᵢ. Pas de superviseur.
- Les philosophes communiquent par messages HTTP. Un message peut être **retardé, réordonné, perdu**,
  ou **reçu alors que son acquittement est perdu** (l'émetteur croit à un échec et renvoie).
- Les philosophes ne tombent pas définitivement en panne (sinon : voir §8, limites).

## 2. Règle d'attribution des deux fourchettes
Le sujet autorise deux fourchettes **quelconques**. La règle est appliquée par le **demandeur**, qui
annonce ses fourchettes dans sa demande : les autres n'ont pas besoin de la connaître.

| `FORK_RULE` | Règle |
|---|---|
| `NEIGHBORS` (défaut) | Pᵢ utilise Fᵢ et F₍ᵢ₊₁₎ mod N (table ronde) |
| `RANDOM` | à chaque repas, deux fourchettes distinctes tirées au hasard ; graine = (id, n° de repas) → reproductible |

## 3. Messages

| Message | Émetteur → destinataires | Contenu | Endpoint | Fiabilité |
|---|---|---|---|---|
| REQUEST | demandeur → tous les autres | id, horodatage de Lamport, fourchettes | `POST /api/token/request` | **rediffusé** (même horodatage) toutes les `request-retry-ms` tant que les jetons ne sont pas là |
| TOKEN | détenteur → un demandeur | fourchette, de, vers, horodatage, **seq** | `POST /api/token/transfer` | **renvoyé** toutes les `transfer-retry-ms` jusqu'à acquittement |
| DONE | demandeur servi → tous les autres | id, horodatage de la demande | `POST /api/token/done` | 3 essais (sa perte n'est pas grave, voir §5) |

## 4. État local de chaque philosophe
- `tokens` : jetons détenus ;
- `queues[f]` : demandes des autres pour la fourchette f, **triées par (horodatage, id)** — l'ordre total
  de Lamport. Une même demande reçue plusieurs fois n'est stockée qu'une fois ;
- `myRequest` : ma demande en cours (ou rien), `eating` : je mange ;
- `seq[f]` : dernière version connue du jeton de f ; `satisfied[p]` : dernière demande satisfaite de p.

## 5. Règles

**Avoir faim** : horloge `H := H + 1` ; `myRequest := (H, id, fourchettes)` ; diffusion de REQUEST.
Attente (sans attente active : `wait/notifyAll`) jusqu'à détenir les deux jetons, avec rediffusion
périodique de la **même** demande (on garde sa priorité).

**Recevoir REQUEST(p, t, F)** : `H := max(H, t) + 1` ; si `satisfied[p] ≥ t` on ignore (DONE déjà reçu,
messages réordonnés) ; on retire les demandes plus anciennes de p (une seule demande en cours par
philosophe) ; on l'ajoute à `queues[f]` pour chaque f ∈ F ; puis **décision** sur chaque jeton détenu.

**Décision pour un jeton f détenu** (cœur du protocole) :
1. je mange avec f → je le garde ;
2. personne ne demande f → je le garde ;
3. j'ai besoin de f et **ma demande est plus ancienne** que la plus ancienne demande en attente → je le garde ;
4. sinon je le **donne au demandeur le plus ancien**, même si j'ai faim (je cède à plus prioritaire).

**Donner f** : retirer f de `tokens` **avant** l'envoi, `seq[f] := seq[f] + 1`, envoyer TOKEN(f, seq)
et le renvoyer jusqu'à acquittement. Le jeton n'est **jamais** remis localement en cas d'échec.

**Recevoir TOKEN(f, seq)** : si destinataire ≠ moi → refus (400). Si `seq ≤ seq[f]` → **doublon**,
ignoré mais acquitté. Sinon `seq[f] := seq`, ajout à `tokens`, réveil du philosophe, décision.

**Commencer à manger** : quand j'ai les deux jetons → `eating := true`, `myRequest := ∅`, diffusion de DONE.

**Finir de manger** : `eating := false`, décision sur tous mes jetons (ils partent vers les plus anciens demandeurs).

**Recevoir DONE(p, t)** : `satisfied[p] := max(…, t)`, retrait des demandes de p jusqu'à t.
Si un DONE est perdu, la demande obsolète reste en file : au pire un jeton est envoyé à p qui n'en a
plus besoin et le fait suivre ; elle disparaît à la demande suivante de p (qui la remplace).

## 6. Pourquoi c'est correct (argument informel)

**Sûreté – une fourchette n'est jamais utilisée par deux philosophes.**
Il existe au plus un exemplaire utilisable de chaque jeton : il est retiré chez l'émetteur avant l'envoi,
et un transfert reçu deux fois (renvoi après perte d'acquittement) a un `seq` déjà vu → ignoré. Un jeton
« en transit » n'est utilisable par personne. Manger exige de détenir les jetons, et un jeton n'est
jamais cédé pendant le repas (règle 1).

**Pas d'interblocage.**
Soit R la demande en attente la plus ancienne du système (ordre total (horodatage, id)). Tout détenteur
d'un jeton dont R a besoin : soit ne mange pas avec et le donne au plus ancien demandeur — R, puisqu'il a
reçu R grâce à la rediffusion (règles 2-4) ; soit mange et le donnera à la fin de son repas (fini).
Il ne peut pas le garder par la règle 3 puisque R est plus ancienne que sa propre demande. R obtient donc
ses deux jetons. Aucune attente circulaire n'est possible : les priorités forment un ordre total.

**Pas de famine (équité).**
Après réception de ma demande d'horodatage t, l'horloge de tout philosophe dépasse t (règle de Lamport) :
ses demandes suivantes sont plus récentes que la mienne. Le nombre de demandes plus anciennes que la mienne
est donc fini ; chacune est servie (point précédent) ; ma demande finit par être la plus ancienne et
par être servie. Les demandes sont servies globalement dans l'ordre de leurs horodatages.

C'est un argument, pas une preuve formelle : une vérification exhaustive (TLA+, model checking) serait
nécessaire pour couvrir tous les entrelacements (voir la stratégie de tests).

## 7. Concurrence dans un philosophe
Les `on*()` sont appelées par les threads HTTP pendant que la boucle du philosophe attend :
tout l'état est sous `synchronized (this)`. **Aucun envoi réseau sous verrou** : les décisions sont
prises sous verrou, les envois partent ensuite via un pool dédié (sinon deux philosophes qui s'envoient
un message en même temps pourraient se bloquer mutuellement). L'horloge de Lamport est la **même** que
celle des événements envoyés au moniteur.

## 8. Limites
- **Panne définitive d'un philosophe** : les jetons qu'il détient (ou qu'on lui transmet) sont perdus.
  Mesuré : après `kill -9` de P2, plus aucun repas dans tout le système (blocage en cascade par la règle
  de priorité), mais toujours 0 violation. Régénérer un jeton exige de savoir avec certitude qu'il est
  perdu (détection de panne + consensus), sinon on risque deux exemplaires.
- **Redémarrage** : un philosophe qui redémarre recrée le jeton de sa fourchette ; si ce jeton circulait,
  il y aurait deux exemplaires. Il faudrait persister l'état ou demander l'état aux autres au démarrage.
- **Coût** : environ 2(N-1) messages par repas (REQUEST + DONE diffusés) + les transferts ; mesuré ≈ 10
  messages par repas pour N = 5, ≈ 16 pour N = 8.
- Les philosophes doivent connaître la liste de tous les participants (`philosopher.peers`).

Ces limites sont précisément ce qu'apporte un service de coordination (partie 3.4).

## 9. Références
Algorithmes dont ce protocole s'inspire : Lamport (1978, horloges logiques et exclusion mutuelle),
Ricart–Agrawala (priorité par horodatage), Suzuki–Kasami (exclusion mutuelle par jeton),
Chandy–Misra (dîner des philosophes « hygiénique »). Voir les ressources du sujet
(DCS-Book, notes « mutex » de Rutgers).
