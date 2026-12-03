package fr.cytech.philosophes.common.dto;

/** Réponse du supervisor-service à une demande portant sur une fourchette (ou une paire). */
public record ForkReply(boolean granted, String message) {
}
