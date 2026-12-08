package fr.cytech.philosophes.philosopher.client;

import fr.cytech.philosophes.common.event.EventType;
import fr.cytech.philosophes.common.event.PhilosopherEvent;
import fr.cytech.philosophes.philosopher.config.PhilosopherProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;

/** Envoie les événements HUNGRY / EATING / DONE au monitor-service. */
@Component
public class MonitorClient {

    private static final Logger log = LoggerFactory.getLogger(MonitorClient.class);

    private final RestClient rest;

    public MonitorClient(PhilosopherProperties props, SimpleClientHttpRequestFactory factory) {
        this.rest = RestClient.builder().requestFactory(factory).baseUrl(props.monitorUrl()).build();
    }

    public void send(int philosopherId, EventType type, long logicalTimestamp, List<Integer> forks) {
        PhilosopherEvent event = new PhilosopherEvent(philosopherId, type, logicalTimestamp, Instant.now(), forks);
        log.info("P{} {} (horloge={}, fourchettes={})", philosopherId, type, logicalTimestamp, forks);
        try {
            rest.post().uri("/api/events").body(event).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            // Le moniteur n'est qu'un observateur : son absence ne doit pas bloquer le philosophe.
            log.warn("Moniteur injoignable : {}", e.getMessage());
        }
    }
}
