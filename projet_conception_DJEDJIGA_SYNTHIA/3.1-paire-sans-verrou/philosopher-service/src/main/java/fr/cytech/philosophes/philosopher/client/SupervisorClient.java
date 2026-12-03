package fr.cytech.philosophes.philosopher.client;

import fr.cytech.philosophes.common.dto.ForkPairRequest;
import fr.cytech.philosophes.common.dto.ForkReply;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Appels REST vers le supervisor-service (parties 2 et 3). */
@Component
public class SupervisorClient {

    private final RestClient rest;

    public SupervisorClient(PhilosopherProperties props, SimpleClientHttpRequestFactory factory) {
        this.rest = RestClient.builder().requestFactory(factory).baseUrl(props.supervisorUrl()).build();
    }

    public boolean isAvailable(int forkId) {
        Boolean b = rest.get().uri("/api/forks/{id}/available", forkId).retrieve().body(Boolean.class);
        return Boolean.TRUE.equals(b);
    }

    public ForkReply acquire(int forkId, int philosopherId) {
        return rest.post().uri("/api/forks/{id}/acquire?philosopherId={p}", forkId, philosopherId)
                .retrieve().body(ForkReply.class);
    }

    public ForkReply release(int forkId, int philosopherId) {
        return rest.post().uri("/api/forks/{id}/release?philosopherId={p}", forkId, philosopherId)
                .retrieve().body(ForkReply.class);
    }

    public ForkReply acquirePair(ForkPairRequest req) {
        return rest.post().uri("/api/forks/pair/acquire").body(req).retrieve().body(ForkReply.class);
    }

    public void releasePair(ForkPairRequest req) {
        rest.post().uri("/api/forks/pair/release").body(req).retrieve().toBodilessEntity();
    }
}
