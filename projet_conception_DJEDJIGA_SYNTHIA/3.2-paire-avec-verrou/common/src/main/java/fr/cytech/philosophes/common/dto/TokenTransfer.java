package fr.cytech.philosophes.common.dto;

/** Partie 3.3 : message de transfert du jeton d'une fourchette. */
public record TokenTransfer(int forkId, int fromId, int toId, long timestamp) {
}
