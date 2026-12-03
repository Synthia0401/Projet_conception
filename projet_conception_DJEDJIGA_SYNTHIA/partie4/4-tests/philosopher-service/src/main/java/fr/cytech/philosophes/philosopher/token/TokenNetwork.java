package fr.cytech.philosophes.philosopher.token;

import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;

/**
 * Envoi des messages du protocole vers un autre philosophe.
 *
 * Interface plutôt que HTTP en dur : en production c'est {@link HttpTokenNetwork} ; dans les tests,
 * un réseau simulé en mémoire (latence, pertes, doublons) permet de tester le protocole sans HTTP.
 * Chaque méthode renvoie true si le destinataire a ACQUITTÉ le message, false sinon (perdu, refusé,
 * ou réponse perdue : dans ce dernier cas le message a pu être reçu quand même).
 */
public interface TokenNetwork {

    boolean sendRequest(int to, TokenRequest request);

    boolean sendTransfer(int to, TokenTransfer transfer);

    boolean sendDone(int to, TokenDone done);
}
