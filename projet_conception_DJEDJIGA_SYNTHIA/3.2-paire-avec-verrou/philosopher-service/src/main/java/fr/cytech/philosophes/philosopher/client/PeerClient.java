package fr.cytech.philosophes.philosopher.client;

import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.ArrayList;
import java.util.List;

/** Partie 3.3 / 5 : messages HTTP entre philosophes. peers[i] = URL du philosophe i. */
@Component
public class PeerClient {

    private static final Logger log = LoggerFactory.getLogger(PeerClient.class);

    private final PhilosopherProperties props;
    private final List<RestClient> peers = new ArrayList<>();

    public PeerClient(PhilosopherProperties props, SimpleClientHttpRequestFactory factory) {
        this.props = props;
        if (props.peers() != null) {
            for (String url : props.peers()) {
                peers.add(RestClient.builder().requestFactory(factory).baseUrl(url).build());
            }
        }
    }

    /**
     * Envoi d'un message à un pair.
     * @return true si le message a été reçu (réponse 2xx), false sinon
     */
    public boolean send(int peerId, String path, Object body) {
        try {
            peers.get(peerId).post().uri(path).body(body).retrieve().toBodilessEntity();
            return true;
        } catch (RestClientException e) {
            log.warn("P{} -> P{} {} échec : {}", props.id(), peerId, path, e.getMessage());
            // TODO partie 3.3 / 4 : retransmission ? file de messages en attente ? (Resilience4j possible)
            return false;
        }
    }

    /** Envoi à tous les autres philosophes. */
    public void broadcast(String path, Object body) {
        // TODO séquentiel ici : faut-il paralléliser ? que faire si un pair ne répond pas ?
        for (int i = 0; i < peers.size(); i++) {
            if (i != props.id()) {
                send(i, path, body);
            }
        }
    }

    public <T> T call(int peerId, String path, Object body, Class<T> responseType) {
        return peers.get(peerId).post().uri(path).body(body).retrieve().body(responseType);
    }

    public int size() {
        return peers.size();
    }
}
