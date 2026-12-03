package fr.cytech.philosophes.philosopher.token;

import fr.cytech.philosophes.common.dto.TokenDone;
import fr.cytech.philosophes.common.dto.TokenRequest;
import fr.cytech.philosophes.common.dto.TokenTransfer;
import fr.cytech.philosophes.philosopher.client.PeerClient;
import org.springframework.stereotype.Component;

/** Les messages du protocole en HTTP (POST JSON), via {@link PeerClient} (timeouts configurés). */
@Component
public class HttpTokenNetwork implements TokenNetwork {

    private final PeerClient peers;

    public HttpTokenNetwork(PeerClient peers) {
        this.peers = peers;
    }

    @Override
    public boolean sendRequest(int to, TokenRequest request) {
        return peers.send(to, "/api/token/request", request);
    }

    @Override
    public boolean sendTransfer(int to, TokenTransfer transfer) {
        return peers.send(to, "/api/token/transfer", transfer);
    }

    @Override
    public boolean sendDone(int to, TokenDone done) {
        return peers.send(to, "/api/token/done", done);
    }
}
