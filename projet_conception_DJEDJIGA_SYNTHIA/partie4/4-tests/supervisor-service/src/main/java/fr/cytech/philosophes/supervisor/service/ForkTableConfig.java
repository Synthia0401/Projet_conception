package fr.cytech.philosophes.supervisor.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Choix de l'implémentation via la propriété supervisor.mode (NAIVE ou LOCKED). */
@Configuration
public class ForkTableConfig {

    @Bean
    public ForkTable forkTable(@Value("${supervisor.mode:NAIVE}") String mode,
                               @Value("${supervisor.fork-count:5}") int forkCount,
                               @Value("${supervisor.race-delay-ms:0}") long raceDelayMs) {
        return switch (mode.toUpperCase()) {
            case "LOCKED" -> new LockedForkTable(forkCount, raceDelayMs);
            default -> new NaiveForkTable(forkCount, raceDelayMs);
        };
    }
}
