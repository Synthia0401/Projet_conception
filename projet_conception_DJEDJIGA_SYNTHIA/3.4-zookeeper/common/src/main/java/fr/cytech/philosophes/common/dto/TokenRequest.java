package fr.cytech.philosophes.common.dto;

import java.util.List;

/**
 * Partie 3.3 – message REQUEST, diffusé à tous les autres philosophes par celui qui a faim.
 * Le couple (timestamp, requesterId) donne sa priorité : plus petit = plus ancien = prioritaire.
 *
 * @param requesterId identifiant du demandeur
 * @param timestamp   horodatage de Lamport de la demande (identique en cas de rediffusion)
 * @param forkIds     les deux fourchettes demandées (règle d'attribution du demandeur)
 */
public record TokenRequest(int requesterId, long timestamp, List<Integer> forkIds) {

    public TokenRequest {
        forkIds = List.copyOf(forkIds);
    }
}
