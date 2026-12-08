package fr.cytech.philosophes.supervisor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Partie 2 : superviseur naïf (aucun verrou, aucun contrôle global). */
@Configuration
public class ForkTableConfig {

    @Bean
    public ForkTable forkTable(@Value("${supervisor.fork-count:5}") int forkCount,
                               @Value("${supervisor.race-delay-ms:0}") long raceDelayMs) {
        return new NaiveForkTable(forkCount, raceDelayMs);
    }
}
