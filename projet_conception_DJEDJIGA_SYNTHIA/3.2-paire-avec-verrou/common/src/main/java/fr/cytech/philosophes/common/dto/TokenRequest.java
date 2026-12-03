package fr.cytech.philosophes.common.dto;

/**
 * Partie 3.3 : demande diffusée par un philosophe qui veut manger.
 *
 * @param requesterId identifiant du demandeur
 * @param timestamp   horodatage logique de la demande
 * @param forkIds     fourchettes demandées (selon VOTRE règle d'attribution)
 */
public record TokenRequest(int requesterId, long timestamp, java.util.List<Integer> forkIds) {
}
