package fr.cytech.philosophes.common.dto;

/** Partie 3 : demande des deux fourchettes en une seule requête. */
public record ForkPairRequest(int philosopherId, int leftFork, int rightFork) {
}
