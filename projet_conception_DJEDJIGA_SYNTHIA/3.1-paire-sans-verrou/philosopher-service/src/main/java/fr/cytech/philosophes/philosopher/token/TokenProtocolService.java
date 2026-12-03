package fr.cytech.philosophes.philosopher.token;

import fr.cytech.philosophes.common.clock.LamportClock;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.client.PeerClient;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Partie 3.3 : protocole distribué par jetons. C'EST VOUS QUI LE CONCEVEZ.
 *
 * Données du sujet :
 *  - P_i gère la fourchette F_i, donc possède au départ le jeton de F_i ;
 *  - une demande est diffusée à tous, avec id du demandeur + horodatage logique ;
 *  - chaque philosophe mémorise les demandes reçues et peut transférer ses jetons ;
 *  - on ne mange qu'avec les deux jetons des fourchettes attribuées.
 *
 * Questions à trancher (et à écrire dans docs/protocole-jetons.md) :
 *  - règle d'attribution des 2 fourchettes à un demandeur ?
 *  - à qui donner un jeton quand plusieurs demandes sont en attente (ordre (timestamp, id) ?) ;
 *  - que faire d'une demande reçue pendant qu'on mange / qu'on attend soi-même ?
 *  - comment éviter interblocage et famine ? retransmission / timeout ?
 *
 * Attention : les méthodes on*() sont appelées par les threads HTTP, en parallèle de la boucle
 * du philosophe -> protéger l'état partagé.
 */
@Service
public class TokenProtocolService {

    private static final Logger log = LoggerFactory.getLogger(TokenProtocolService.class);

    private final PhilosopherProperties props;
    private final PeerClient peers;
    private final LamportClock clock;

    /** Jetons actuellement détenus par ce philosophe. */
    private final Set<Integer> heldTokens = ConcurrentHashMap.newKeySet();

    // TODO structure pour mémoriser les demandes reçues (file de priorité ? map par demandeur ?)

    // TODO état local : ma demande en cours, est-ce que je mange, fourchettes que je veux...

    public TokenProtocolService(PhilosopherProperties props, PeerClient peers, LamportClock clock) {
        this.props = props;
        this.peers = peers;
        this.clock = clock;
        heldTokens.add(props.id()); // au départ P_i détient le jeton de F_i
    }

    /** Règle d'attribution automatique des deux fourchettes. */
    public List<Integer> forksFor(int philosopherId) {
        // TODO
        throw new UnsupportedOperationException("TODO règle d'attribution");
    }

    /** Appelé par la boucle du philosophe : diffuse la demande puis bloque jusqu'à avoir les 2 jetons. */
    public void requestAndWait() throws InterruptedException {
        // TODO 1. horodater  2. diffuser via peers.broadcast("/api/token/request", ...)  3. attendre les jetons
        throw new UnsupportedOperationException("TODO partie 3.3");
    }

    /** Fin du repas : libérer et éventuellement transmettre les jetons aux demandeurs en attente. */
    public void release() {
        // TODO
        throw new UnsupportedOperationException("TODO partie 3.3");
    }

    /** Réception d'une demande d'un autre philosophe (thread HTTP). */
    public void onRequest(TokenRequest request) {
        // TODO mettre à jour l'horloge, mémoriser, transférer le jeton si les règles le permettent
        log.info("P{} reçoit demande {}", props.id(), request);
        throw new UnsupportedOperationException("TODO partie 3.3");
    }

    /** Réception d'un jeton (thread HTTP). */
    public void onToken(TokenTransfer transfer) {
        // TODO
        log.info("P{} reçoit jeton {}", props.id(), transfer);
        throw new UnsupportedOperationException("TODO partie 3.3");
    }

    public Set<Integer> heldTokens() {
        return Set.copyOf(heldTokens);
    }
}
