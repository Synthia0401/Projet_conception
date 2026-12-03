package fr.cytech.philosophes.common.dto;

/**
 * Partie 3.3 – message TOKEN : transfert du jeton (unique) d'une fourchette.
 *
 * @param forkId    fourchette concernée
 * @param fromId    émetteur
 * @param toId      destinataire (un autre philosophe rejette le message)
 * @param timestamp horodatage de Lamport de l'envoi
 * @param seq       numéro de version du jeton, +1 à chaque transfert. Permet au destinataire
 *                  d'ignorer un doublon (message retransmis alors qu'il avait déjà été reçu) :
 *                  un jeton ne peut donc jamais être dupliqué par une retransmission.
 */
public record TokenTransfer(int forkId, int fromId, int toId, long timestamp, long seq) {
}
