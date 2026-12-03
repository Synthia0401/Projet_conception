package fr.cytech.philosophes.philosopher.strategy;

import fr.cytech.philosophes.philosopher.token.TokenProtocolService;

/** Partie 3.3 : délègue au protocole distribué par jetons. */
public class TokenStrategy implements ForkStrategy {

    private final TokenProtocolService protocol;

    public TokenStrategy(TokenProtocolService protocol) {
        this.protocol = protocol;
    }

    @Override
    public void acquireForks() throws InterruptedException {
        protocol.requestAndWait();
    }

    @Override
    public void releaseForks() {
        protocol.release();
    }
}
