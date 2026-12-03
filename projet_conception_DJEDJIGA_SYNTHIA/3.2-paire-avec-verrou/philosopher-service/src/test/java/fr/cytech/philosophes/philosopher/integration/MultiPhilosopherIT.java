package fr.cytech.philosophes.philosopher.integration;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;

/**
 * Parties 4.2 / 4.3 : plusieurs philosophes ensemble.
 * Pistes : démarrer plusieurs contextes Spring sur des ports différents
 * (SpringApplicationBuilder + server.port), ou passer par docker-compose / Testcontainers.
 * Invariant à vérifier : une fourchette n'est jamais détenue par 2 philosophes en même temps.
 */
@Disabled("À activer avec la partie 3.3")
class MultiPhilosopherIT {

    @Test
    void forkNeverHeldByTwoPhilosophers() {
        // TODO
    }

    @Test
    void everyPhilosopherEventuallyEats() {
        // TODO (famine)
    }
}
